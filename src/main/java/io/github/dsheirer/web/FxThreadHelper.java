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
package io.github.dsheirer.web;

import io.github.dsheirer.web.exception.FxThreadTimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * <p>
 * Configuration writes via {@link #setTimeoutSeconds(long)} and {@link #setHeadless(boolean)}
 * are atomic (backed by {@link AtomicLong} and {@link AtomicBoolean}) but intentionally not
 * synchronized with in-flight {@link #runOnFxThread(Runnable)} calls. Dispatchers may observe
 * either the pre-change or post-change value during transition, which is an accepted
 * eventually-consistent trade-off for low-overhead reads.
 */
public class FxThreadHelper
{
    private static final Logger LOGGER = LoggerFactory.getLogger(FxThreadHelper.class);
    private static final AtomicLong sTimeoutSeconds = new AtomicLong(5L);
    private static final AtomicBoolean sHeadless =
            new AtomicBoolean(isHeadlessSafe());

    /** Safely determines whether the runtime environment is headless, catching any security or AWT exception. */
    private static boolean isHeadlessSafe()
    {
        if(Boolean.getBoolean("java.awt.headless"))
        {
            return true;
        }
        try
        {
            return java.awt.GraphicsEnvironment.isHeadless();
        }
        catch(Exception e)
        {
            return true;
        }
    }

    /**
     * Configures the maximum seconds to wait for the JavaFX thread to execute a dispatched task.
     * Defaults to 5 seconds.
     */
    public static void setTimeoutSeconds(long seconds)
    {
        if(seconds <= 0)
        {
            throw new IllegalArgumentException("Timeout must be positive, got: " + seconds);
        }
        sTimeoutSeconds.set(seconds);
    }

    /**
     * Signals that the JVM is running in headless mode (no FX toolkit).  When set, tasks are
     * executed inline on the calling thread instead of being dispatched to the FX thread.
     */
    public static void setHeadless(boolean headless)
    {
        sHeadless.set(headless);
    }

    /**
     * Executes the given runnable on the JavaFX Application Thread without waiting for completion.
     * When already on the FX thread the runnable executes immediately. In headless mode the task
     * also runs inline because no FX toolkit is available.
     *
     * @param task runnable to execute
     */
    public static void runLater(Runnable task)
    {
        if(Platform.isFxApplicationThread())
        {
            task.run();
            return;
        }

        try
        {
            Platform.runLater(task);
        }
        catch(IllegalStateException e)
        {
            boolean headless = sHeadless.get() || isHeadlessSafe();

            if(headless)
            {
                task.run();
                return;
            }

            if(!isFxToolkitInitialized())
            {
                LOGGER.warn("FX dispatch rejected and toolkit does not appear initialized; task was not run inline: {}",
                        task, e);
                throw e;
            }

            LOGGER.warn("FX dispatch rejected despite initialized toolkit; task was not run inline: {}", task, e);
            throw e;
        }
    }

    /**
     * Execute the given runnable on the JavaFX Application Thread and block
     * until it completes.
     * <p>
     * The caller waits on {@code latch.await(sTimeoutSeconds.get(), TimeUnit.SECONDS)}.
     * If the await times out, this method sets an internal {@code cancelled} flag and throws,
     * but that timeout does <em>not</em> guarantee the dispatched FX task never executed.
     * If the FX thread already started the task, it may still complete after timeout and mutate state.
     * Callers must verify state before retrying and should consider increasing
     * {@link #setTimeoutSeconds(long)} rather than blindly retrying mutations on timeout.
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
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AtomicBoolean timedOut = new AtomicBoolean(false);
        try
        {
            Platform.runLater(() ->
            {
                if(timedOut.get())
                {
                    LOGGER.warn("FX dispatch task is executing after caller timeout: {}", task);
                }

                if(cancelled.get())
                {
                    return;
                }

                try
                {
                    task.run();
                    if(timedOut.get())
                    {
                        LOGGER.warn("FX dispatch task completed after caller timeout: {}", task);
                    }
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
            boolean headless = sHeadless.get() || isHeadlessSafe();

            if(headless)
            {
                task.run();
                return;
            }

            // isFxToolkitInitialized() uses Platform.runLater internally and will itself throw
            // IllegalStateException if the toolkit is truly not running. The two branches below
            // therefore produce the same observable outcome (log + rethrow) in the not-initialized
            // case, but the separation provides a finer-grained log message that aids diagnostics
            // when the FX thread is available but rejecting tasks for other reasons.
            if(!isFxToolkitInitialized())
            {
                LOGGER.warn("FX dispatch rejected and toolkit does not appear initialized; task was not run inline: {}",
                        task, e);
                throw e;
            }

            LOGGER.warn("FX dispatch rejected despite initialized toolkit; task was not run inline: {}", task, e);
            throw e;
        }

        try
        {
            if(!latch.await(sTimeoutSeconds.get(), TimeUnit.SECONDS))
            {
                timedOut.set(true);
                cancelled.set(true);
                throw new FxThreadTimeoutException("Timed out waiting for FX thread dispatch");
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            cancelled.set(true);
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

    /**
     * Alias for {@link #runOnFxThread(Runnable)} to make synchronous call sites explicit.
     * <p>
     * See {@link #runOnFxThread(Runnable)} for timeout semantics: a timeout indicates the
     * caller stopped waiting, not that the FX-dispatched task definitely did not execute.
     */
    public static void runAndWait(Runnable task)
    {
        runOnFxThread(task);
    }

    private static final long PROBE_TIMEOUT_MS = 1000L;

    /**
     * Best-effort check for JavaFX toolkit state using a lightweight runLater probe.
     */
    private static boolean isFxToolkitInitialized()
    {
        if(Platform.isFxApplicationThread())
        {
            return true;
        }

        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean executed = new AtomicBoolean(false);

        try
        {
            Platform.runLater(() -> {
                executed.set(true);
                latch.countDown();
            });
        }
        catch(IllegalStateException e)
        {
            return false;
        }

        try
        {
            if(!latch.await(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS))
            {
                return false;
            }
        }
        catch(InterruptedException e)
        {
            Thread.currentThread().interrupt();
            return false;
        }

        return executed.get();
    }
}
