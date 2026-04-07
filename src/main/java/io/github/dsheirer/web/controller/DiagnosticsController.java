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

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.DiagnosticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * REST endpoints for diagnostic report generation and log access.
 */
@RestController
@RequestMapping("/api/v1/diagnostics")
@Tag(name = "Diagnostics", description = "Diagnostic report generation and log access")
public class DiagnosticsController
{
    private static final Logger LOGGER = LoggerFactory.getLogger(DiagnosticsController.class);
    private static final long DELETE_RETRY_DELAY_SECONDS = 5L;
    private final ScheduledExecutorService mCleanupExecutor =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "diagnostics-temp-cleanup");
                t.setDaemon(true);
                return t;
            });

    private final DiagnosticsService mDiagnosticsService;
    private final MutationRateLimiter mMutationRateLimiter;

    public DiagnosticsController(DiagnosticsService diagnosticsService,
                                 MutationRateLimiter mutationRateLimiter)
    {
        mDiagnosticsService = diagnosticsService;
        mMutationRateLimiter = mutationRateLimiter;
    }

    @PreDestroy
    public void shutdownCleanupExecutor()
    {
        mCleanupExecutor.shutdownNow();
    }

    @GetMapping(value = "/reports/processing", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Generate and download a processing-state diagnostic report")
    public ResponseEntity<byte[]> downloadProcessingReport(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Mutation rate limit exceeded");
        }

        Path reportPath;
        try
        {
            reportPath = mDiagnosticsService.generateProcessingReport();
        }
        catch(IOException e)
        {
            LOGGER.error("Failed to generate processing report", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Failed to generate processing report");
        }
        return buildFileDownloadResponse(reportPath);
    }

    @GetMapping(value = "/reports/thread-dump", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Generate and download a thread-dump report")
    public ResponseEntity<byte[]> downloadThreadDumpReport(HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Mutation rate limit exceeded");
        }

        Path reportPath;
        try
        {
            reportPath = mDiagnosticsService.generateThreadDumpReport();
        }
        catch(IOException e)
        {
            LOGGER.error("Failed to generate thread-dump report", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Failed to generate thread-dump");
        }
        return buildFileDownloadResponse(reportPath);
    }

    @PostMapping(value = "/reports/processing", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<byte[]> generateProcessingReport(HttpServletRequest request)
    {
        return downloadProcessingReport(request);
    }

    @PostMapping(value = "/reports/thread-dump", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<byte[]> generateThreadDumpReport(HttpServletRequest request)
    {
        return downloadThreadDumpReport(request);
    }

    @GetMapping("/logs")
    @Operation(summary = "Return recent in-memory log lines with optional substring filter")
    public List<String> getLogs(
            @RequestParam(value = "lines", defaultValue = "200") int lines,
            @RequestParam(value = "filter", required = false) String filter)
    {
        if(lines < 1 || lines > 1_000)
        {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "lines must be between 1 and 1000");
        }

        return mDiagnosticsService.getLogLines(lines, filter);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private ResponseEntity<byte[]> buildFileDownloadResponse(Path reportPath)
    {
        String fileName = reportPath.getFileName().toString();
        byte[] reportBytes = readAndDeleteReport(reportPath, fileName);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_PLAIN);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        headers.setContentLength(reportBytes.length);

        return ResponseEntity.ok().headers(headers).body(reportBytes);
    }

    private byte[] readAndDeleteReport(Path reportPath, String fileName)
    {
        AtomicBoolean fallbackRegistered = new AtomicBoolean(false);

        try
        {
            return Files.readAllBytes(reportPath);
        }
        catch(IOException e)
        {
            LOGGER.error("Failed reading diagnostic report '{}': {}", fileName, e.getMessage(), e);
            registerCleanupFallback(reportPath, fileName, "read failure", fallbackRegistered);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to read diagnostic report");
        }
        finally
        {
            try
            {
                Files.deleteIfExists(reportPath);
            }
            catch(IOException deleteEx)
            {
                LOGGER.warn("Failed to delete temp report '{}': {}", fileName, deleteEx.getMessage());
                registerCleanupFallback(reportPath, fileName,
                        "delete failure", fallbackRegistered);
            }
        }
    }

    private void registerCleanupFallback(Path reportPath,
                                         String fileName,
                                         String reason,
                                         AtomicBoolean fallbackRegistered)
    {
        if(!fallbackRegistered.compareAndSet(false, true))
        {
            return;
        }

        reportPath.toFile().deleteOnExit();
        LOGGER.warn("Registered deleteOnExit fallback for temp report '{}' due to {}", fileName, reason);

        try
        {
            mCleanupExecutor.schedule(() -> {
                try
                {
                    if(Files.deleteIfExists(reportPath))
                    {
                        LOGGER.info("Deleted temp report '{}' on delayed cleanup retry", fileName);
                    }
                }
                catch(IOException retryEx)
                {
                    LOGGER.warn("Delayed cleanup retry failed for temp report '{}': {}",
                            fileName, retryEx.getMessage());
                }
            }, DELETE_RETRY_DELAY_SECONDS, TimeUnit.SECONDS);

            LOGGER.warn("Scheduled delayed cleanup retry for temp report '{}' in {} seconds",
                    fileName, DELETE_RETRY_DELAY_SECONDS);
        }
        catch(RuntimeException scheduleEx)
        {
            LOGGER.warn("Unable to schedule delayed cleanup retry for temp report '{}': {}",
                    fileName, scheduleEx.getMessage());
        }
    }
}
