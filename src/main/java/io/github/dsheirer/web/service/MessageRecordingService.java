/*
 * *****************************************************************************
 * Copyright (C) 2014-2026 Dennis Sheirer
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

package io.github.dsheirer.web.service;

import io.github.dsheirer.dsp.symbol.Dibit;
import io.github.dsheirer.message.IMessage;
import io.github.dsheirer.module.decode.dmr.DMRCrcMaskManager;
import io.github.dsheirer.module.decode.dmr.DMRHardSymbolProcessor;
import io.github.dsheirer.module.decode.dmr.DMRMessageFramer;
import io.github.dsheirer.module.decode.dmr.DMRMessageProcessor;
import io.github.dsheirer.module.decode.dmr.DecodeConfigDMR;
import io.github.dsheirer.module.decode.p25.phase1.P25P1MessageFramer;
import io.github.dsheirer.module.decode.p25.phase1.P25P1MessageProcessor;
import io.github.dsheirer.module.decode.p25.phase2.P25P2MessageFramer;
import io.github.dsheirer.module.decode.p25.phase2.P25P2MessageProcessor;
import io.github.dsheirer.record.binary.BinaryReader;
import io.github.dsheirer.web.dto.DecodedMessageDTO;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Headless message-recording decode service.
 * <p>
 * Accepts a {@code .bits} file path and a protocol name, runs the matching framer+processor
 * pipeline (no DecoderState, no AudioModule), and returns the decoded messages.
 */
public class MessageRecordingService
{
    private static final Logger mLog = LoggerFactory.getLogger(MessageRecordingService.class);
    private static final int MAX_SUMMARY_LENGTH = 256;

    /**
     * Decodes a binary recording using the named protocol.
     *
     * @param bitsPath path to the {@code .bits} recording file
     * @param protocol one of {@code P25P1}, {@code P25P2}, {@code DMR} (case-insensitive)
     * @return list of decoded messages
     * @throws IllegalArgumentException for unrecognised protocol
     */
    public List<DecodedMessageDTO> decode(Path bitsPath, String protocol)
    {
        if(protocol == null || protocol.isBlank())
        {
            throw new IllegalArgumentException("protocol must not be blank");
        }
        return switch(protocol.trim().toUpperCase())
        {
            case "P25P1" -> decodeP25P1(bitsPath);
            case "P25P2" -> decodeP25P2(bitsPath);
            case "DMR"   -> decodeDMR(bitsPath);
            default -> throw new IllegalArgumentException("Unsupported protocol: " + protocol);
        };
    }

    // ── P25 Phase 1 ──────────────────────────────────────────────────────────

    private List<DecodedMessageDTO> decodeP25P1(Path path)
    {
        List<DecodedMessageDTO> messages = new ArrayList<>();

        P25P1MessageFramer framer = new P25P1MessageFramer();
        P25P1MessageProcessor processor = new P25P1MessageProcessor();
        framer.setListener(processor);
        processor.setMessageListener(msg -> messages.add(toDTO("P25P1", msg)));
        framer.start();

        try(BinaryReader reader = new BinaryReader(path, 200))
        {
            while(reader.hasNext())
            {
                ByteBuffer buffer = reader.next();

                ByteBuffer view = buffer.slice();
                while(view.hasRemaining())
                {
                    byte value = view.get();

                    for(int x = 0; x <= 3; x++)
                    {
                        framer.processWithHardSyncDetect(Dibit.parse(value, x));
                    }
                }
            }
        }
        catch(Exception ioe)
        {
            mLog.error("Error reading P25P1 bits file: {}", path, ioe);
            throw new RuntimeException("Failed to decode P25P1 recording: " + path, ioe);
        }
        finally
        {
            runCleanup("stop P25P1 framer", path, framer::stop);
            runCleanup("dispose P25P1 message processor", path, processor::dispose);
        }

        return messages;
    }

    // ── P25 Phase 2 ──────────────────────────────────────────────────────────

    private List<DecodedMessageDTO> decodeP25P2(Path path)
    {
        List<DecodedMessageDTO> messages = new ArrayList<>();

        P25P2MessageFramer framer = new P25P2MessageFramer(null);
        P25P2MessageProcessor processor = new P25P2MessageProcessor();
        framer.setListener(processor);
        processor.setMessageListener(msg -> messages.add(toDTO("P25P2", msg)));

        try(BinaryReader reader = new BinaryReader(path, 200))
        {
            while(reader.hasNext())
            {
                framer.receive(reader.next());
            }
        }
        catch(Exception ioe)
        {
            mLog.error("Error reading P25P2 bits file: {}", path, ioe);
            throw new RuntimeException("Failed to decode P25P2 recording: " + path, ioe);
        }
        finally
        {
            runCleanup("detach P25P2 framer listener", path, () -> framer.setListener(null));
            runCleanup("dispose P25P2 message processor", path, processor::dispose);
        }

        return messages;
    }

    // ── DMR ───────────────────────────────────────────────────────────────────

    private List<DecodedMessageDTO> decodeDMR(Path path)
    {
        List<DecodedMessageDTO> messages = new ArrayList<>();

        DMRCrcMaskManager crcMaskManager = new DMRCrcMaskManager(false);
        DMRMessageFramer framer = new DMRMessageFramer(crcMaskManager);
        DMRHardSymbolProcessor symbolProcessor = new DMRHardSymbolProcessor(framer);
        DecodeConfigDMR config = new DecodeConfigDMR();
        DMRMessageProcessor processor = new DMRMessageProcessor(config, crcMaskManager);
        framer.setListener(processor);
        processor.setMessageListener(msg -> messages.add(toDTO("DMR", msg)));
        framer.start();

        try(BinaryReader reader = new BinaryReader(path, 200))
        {
            while(reader.hasNext())
            {
                symbolProcessor.receive(reader.next());
            }
        }
        catch(Exception ioe)
        {
            mLog.error("Error reading DMR bits file: {}", path, ioe);
            throw new RuntimeException("Failed to decode DMR recording: " + path, ioe);
        }
        finally
        {
            runCleanup("stop DMR framer", path, framer::stop);
            runCleanup("dispose DMR message processor", path, processor::dispose);
        }

        return messages;
    }

    // ── Utility ───────────────────────────────────────────────────────────────

    private static DecodedMessageDTO toDTO(String protocol, IMessage message)
    {
        return new DecodedMessageDTO(protocol, message.getTimestamp(), message.isValid(), summarizeMessage(message));
    }

    private static String summarizeMessage(IMessage message)
    {
        String messageType = message.getClass().getSimpleName();
        String text = String.valueOf(message).replaceAll("\\s+", " ").trim();

        if(text.isEmpty())
        {
            return messageType;
        }

        String summary = messageType + ": " + text;
        if(summary.length() <= MAX_SUMMARY_LENGTH)
        {
            return summary;
        }

        int cutIndex = MAX_SUMMARY_LENGTH - 3;
        if(cutIndex > 0 && Character.isHighSurrogate(summary.charAt(cutIndex - 1)))
        {
            cutIndex--;
        }
        return summary.substring(0, cutIndex) + "...";
    }

    private void runCleanup(String action, Path path, Runnable cleanup)
    {
        try
        {
            cleanup.run();
        }
        catch(Exception e)
        {
            mLog.warn("Error attempting to {} for {}", action, path, e);
        }
    }
}
