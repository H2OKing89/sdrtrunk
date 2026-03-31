/*
 * *****************************************************************************
 * Copyright (C) 2014-2024 Dennis Sheirer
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
package io.github.dsheirer.web;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;

/**
 * Helper for dispatching model mutations that require the JavaFX Application Thread.
 *
 * When called from a background thread (e.g. a Tomcat request thread) the runnable
 * is submitted via {@link Platform#runLater} and the caller blocks until completion
 * or a 5-second timeout.  When already on the FX thread the runnable is invoked
 * directly to avoid dead-locking.
 *
 * In headless environments where the FX toolkit has not been initialised,
 * {@link Platform#isFxApplicationThread()} returns false and
 * {@link Platform#runLater} throws an {@link IllegalStateException}.  In that
 * case the runnable is executed inline on the calling thread.
 */
public class FxThreadHelper
{
    private static final long TIMEOUT_SECONDS = 5;

    /**
     * Execute the given runnable on the JavaFX Application Thread and block
     * until it completes.
     *
     * @param task runnable to execute
     * @throws RuntimeException if the dispatch is interrupted or times out
     */
    public static void runOnFxThread(Runnable task)
    {
        if(Platform.isFxApplicationThread())
        {
            task.run();
            return;
        }

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> taskError = new AtomicReference<>();
        try
        {
            Platform.runLater(() ->
            {
                try
                {
                    task.run();
                }
                catch(Throwable t)
                {
                    taskError.set(t);
                }
                finally
                {
                    latch.countDown();
                }
            });
        }
        catch(IllegalStateException e)
        {
            // FX toolkit not initialised (headless mode) – run inline.
            task.run();
            return;
        }

        try
        {
            if(!latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                throw new RuntimeException("Timed out waiting for FX thread dispatch");
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while waiting for FX thread dispatch", e);
        }

        Throwable error = taskError.get();
        if(error != null)
        {
            if(error instanceof RuntimeException re)
            {
                throw re;
            }
            if(error instanceof Error err)
            {
                throw err;
            }
            throw new RuntimeException(error);
        }
    }
}
