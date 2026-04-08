/*
 * *****************************************************************************
 * Copyright (C) 2014-2025 Dennis Sheirer
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 * ****************************************************************************
 */

package io.github.dsheirer.map;

import io.github.dsheirer.alias.Alias;
import io.github.dsheirer.alias.AliasList;
import io.github.dsheirer.alias.AliasModel;
import io.github.dsheirer.identifier.Form;
import io.github.dsheirer.identifier.Identifier;
import io.github.dsheirer.identifier.configuration.AliasListConfigurationIdentifier;
import io.github.dsheirer.module.decode.event.PlottableDecodeEvent;
import io.github.dsheirer.sample.Listener;
import java.awt.EventQueue;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import javax.swing.table.AbstractTableModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Table model for plottable entity history elements.
 */
public class PlottableEntityModel extends AbstractTableModel implements Listener<PlottableDecodeEvent>
{
    private static final Logger LOGGER = LoggerFactory.getLogger(PlottableEntityModel.class);
    private static final int COLUMN_ID = 0;
    private static final int COLUMN_ALIAS = 1;
    private static final int COLUMN_ALIAS_LIST = 2;
    private static final String[] COLUMN_NAMES = {"ID", "Alias", "List"};
    private static final String KEY_NO_ALIAS_LIST = "(no alias list)";
    private static final String KEY_SEPARATOR = "\u001F";
    private Map<String,PlottableEntityHistory> mEntityHistoryMap = new HashMap<>();
    private Map<PlottableEntityHistory,String> mHistoryToKeyMap = new HashMap<>();
    private List<PlottableEntityHistory> mEntityHistories = new ArrayList<>();
    private List<IPlottableUpdateListener> mPlottableUpdateListeners = new ArrayList<>();
    private AliasModel mAliasModel;

    /**
     * Constructs an instance
     * @param aliasModel to lookup aliases
     */
    public PlottableEntityModel(AliasModel aliasModel)
    {
        mAliasModel = aliasModel;
    }

    /**
     * Deletes all tracks and histories.
     */
    public void deleteAllTracks()
    {
        Runnable action = () -> {
            if(!mEntityHistories.isEmpty())
            {
                int firstRow = 0;
                int lastRow = mEntityHistories.size() - 1;
                List<PlottableEntityHistory> removed = new ArrayList<>(mEntityHistories);
                mEntityHistoryMap.clear();
                mHistoryToKeyMap.clear();
                mEntityHistories.clear();
                fireTableRowsDeleted(firstRow, lastRow);

                for(IPlottableUpdateListener listener : mPlottableUpdateListeners)
                {
                    try
                    {
                        for(PlottableEntityHistory entityHistory : removed)
                        {
                            listener.removePlottableEntity(entityHistory);
                        }
                        listener.entitiesUpdated();
                    }
                    catch(Exception e)
                    {
                        LOGGER.warn("Error notifying plottable update listener {} while deleting all tracks", listener, e);
                    }
                }
            }
        };

        if(EventQueue.isDispatchThread())
        {
            action.run();
        }
        else
        {
            try
            {
                EventQueue.invokeAndWait(action);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
                LOGGER.warn("Interrupted while deleting all tracks", e);
                throw new RuntimeException("Interrupted while deleting all tracks", e);
            }
            catch(InvocationTargetException e)
            {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                LOGGER.error("Failed to delete all tracks on the EDT", cause);
                throw new RuntimeException("Failed to delete all tracks", cause);
            }
        }
    }

    /**
     * Deletes the tracks from both the map and entity histories and fires a table model changed event.
     *
     * <p>This method blocks until removal work completes on the EDT.
     *
     * @param tracksToDelete to delete
     */
    public void delete(List<PlottableEntityHistory> tracksToDelete)
    {
        Runnable action = () ->
        {
            TreeSet<Integer> removedIndices = new TreeSet<>();

            for(PlottableEntityHistory track : tracksToDelete)
            {
                int index = mEntityHistories.indexOf(track);
                if(index >= 0)
                {
                    removedIndices.add(index);
                }
            }

            if(removedIndices.isEmpty())
            {
                return;
            }

            List<int[]> deletedRanges = new ArrayList<>();
            int rangeStart = removedIndices.first();
            int rangeEnd = rangeStart;

            for(Integer index : removedIndices.tailSet(rangeStart, false))
            {
                if(index == rangeEnd + 1)
                {
                    rangeEnd = index;
                }
                else
                {
                    deletedRanges.add(new int[]{rangeStart, rangeEnd});
                    rangeStart = index;
                    rangeEnd = index;
                }
            }

            deletedRanges.add(new int[]{rangeStart, rangeEnd});

            for(int rangeIndex = deletedRanges.size() - 1; rangeIndex >= 0; rangeIndex--)
            {
                int[] deletedRange = deletedRanges.get(rangeIndex);
                int deleteStart = deletedRange[0];
                int deleteEnd = deletedRange[1];

                List<PlottableEntityHistory> removedTracks =
                        new ArrayList<>(mEntityHistories.subList(deleteStart, deleteEnd + 1));

                mEntityHistories.subList(deleteStart, deleteEnd + 1).clear();

                for(PlottableEntityHistory track : removedTracks)
                {
                    String key = mHistoryToKeyMap.remove(track);

                    if(key != null)
                    {
                        mEntityHistoryMap.remove(key);
                    }

                    for(IPlottableUpdateListener listener : mPlottableUpdateListeners)
                    {
                        try
                        {
                            listener.removePlottableEntity(track);
                        }
                        catch(Exception e)
                        {
                            LOGGER.warn("Error notifying plottable update listener {} while removing track {}",
                                    listener, track, e);
                        }
                    }
                }

                fireTableRowsDeleted(deleteStart, deleteEnd);
            }

            for(IPlottableUpdateListener listener : mPlottableUpdateListeners)
            {
                try
                {
                    listener.entitiesUpdated();
                }
                catch(Exception e)
                {
                    LOGGER.warn("Error notifying plottable update listener {} after delete", listener, e);
                }
            }
        };

        if(EventQueue.isDispatchThread())
        {
            action.run();
        }
        else
        {
            try
            {
                EventQueue.invokeAndWait(action);
            }
            catch(InterruptedException e)
            {
                Thread.currentThread().interrupt();
                LOGGER.warn("Interrupted while deleting tracks", e);
                throw new RuntimeException("Interrupted while deleting tracks", e);
            }
            catch(InvocationTargetException e)
            {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                LOGGER.error("Failed to delete tracks on the EDT", cause);
                throw new RuntimeException("Failed to delete tracks", cause);
            }
        }
    }

    @Override
    public void receive(PlottableDecodeEvent plottableDecodeEvent)
    {
        if(plottableDecodeEvent.isValidLocation())
        {
            //Add or update the event on the swing event thread
            EventQueue.invokeLater(() -> {
                Identifier<?> from = plottableDecodeEvent.getIdentifierCollection().getFromIdentifier();

                if(from != null && from.getForm() != Form.LOCATION)
                {
                    AliasListConfigurationIdentifier aliasList = plottableDecodeEvent.getIdentifierCollection().getAliasListConfiguration();
                        String key = (aliasList != null ? aliasList.toString() : KEY_NO_ALIAS_LIST)
                            + KEY_SEPARATOR + from;

                    PlottableEntityHistory entityHistory = mEntityHistoryMap.get(key);

                    if(entityHistory == null)
                    {
                        entityHistory = new PlottableEntityHistory(from, plottableDecodeEvent);
                        mEntityHistories.add(entityHistory);
                        mEntityHistoryMap.put(key, entityHistory);
                        mHistoryToKeyMap.put(entityHistory, key);
                        int index = mEntityHistories.indexOf(entityHistory);
                        fireTableRowsInserted(index, index);
                    }
                    else
                    {
                        entityHistory.add(plottableDecodeEvent);
                        int index = mEntityHistories.indexOf(entityHistory);
                        fireTableRowsUpdated(index, index);
                    }

                    for(IPlottableUpdateListener listener : mPlottableUpdateListeners)
                    {
                        listener.addPlottableEntity(entityHistory);
                    }
                }
                else
                {
//                    LOGGER.warn("Received plottable decode event that does not contain a FROM identifier - cannot plot");
                }
            });
        }
    }

    @Override
    public String getColumnName(int column)
    {
        if(0 <= column && column < COLUMN_NAMES.length)
        {
            return COLUMN_NAMES[column];
        }

        return "error!";
    }

    @Override
    public int getRowCount()
    {
        return mEntityHistories.size();
    }

    @Override
    public int getColumnCount()
    {
        return COLUMN_NAMES.length;
    }

    /**
     * Get the plottable entity history for the specified model index
     * @param index in the model
     * @return entity history or null.
     */
    public PlottableEntityHistory get(int index)
    {
        if(index >= 0 && index < mEntityHistories.size())
        {
            return mEntityHistories.get(index);
        }

        return null;
    }

    /**
     * Get all plottable entity histories.
     */
    public List<PlottableEntityHistory> getAll()
    {
        return new ArrayList<>(mEntityHistories);
    }

    /**
     * Gets a plottable entity history by its internal alias-list+identifier key.
     *
     * @param key internal key composed from alias-list name and identifier string
     * @return matching history or null if not present
     */
    public PlottableEntityHistory getByEntityKey(String key)
    {
        if(key == null)
        {
            return null;
        }

        return mEntityHistoryMap.get(key);
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex)
    {
        PlottableEntityHistory history = mEntityHistories.get(rowIndex);

        if(history != null)
        {
            switch(columnIndex)
            {
                case COLUMN_ID:
                    Identifier<?> identifier = history.getIdentifier();

                    if(identifier != null)
                    {
                        return identifier.toString();
                    }
                    else
                    {
                        return "(no ID)";
                    }
                case COLUMN_ALIAS:
                    Identifier<?> aliasListConfig = history.getIdentifierCollection().getAliasListConfiguration();
                    if(aliasListConfig != null)
                    {
                        AliasList al = mAliasModel.getAliasList(aliasListConfig.toString());

                        if(al != null)
                        {
                            List<Alias> aliases = al.getAliases(history.getIdentifier());

                            if(!aliases.isEmpty())
                            {
                                return aliases.get(0).getName();
                            }
                        }
                    }
                    break;
                case COLUMN_ALIAS_LIST:
                    Identifier<?> aliasList = history.getIdentifierCollection().getAliasListConfiguration();
                    if(aliasList != null)
                    {
                        return aliasList.toString();
                    }
                    else
                    {
                        return "(no alias list)";
                    }
                default:
                    throw new IllegalArgumentException("Unexpected column index");
            }
        }

        return null;
    }

    public void addListener(IPlottableUpdateListener listener)
    {
        mPlottableUpdateListeners.add(listener);
    }

    public void removeListener(IPlottableUpdateListener listener)
    {
        mPlottableUpdateListeners.remove(listener);
    }
}
