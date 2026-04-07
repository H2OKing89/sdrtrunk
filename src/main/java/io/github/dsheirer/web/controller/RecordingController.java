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

import io.github.dsheirer.web.dto.DecodedMessageDTO;
import io.github.dsheirer.web.dto.RecordingDTO;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.MessageRecordingService;
import io.github.dsheirer.web.service.RecordingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * REST endpoints for audio recording management and binary recording decode.
 */
@RestController
@RequestMapping("/api/v1/recordings")
@Tag(name = "Recordings", description = "Audio recording file management and binary decode")
public class RecordingController
{
    private static final long MAX_DECODE_UPLOAD_BYTES = 50L * 1024 * 1024;
    private final RecordingService mRecordingService;
    private final MessageRecordingService mMessageRecordingService;
    private final MutationRateLimiter mMutationRateLimiter;

    public RecordingController(RecordingService recordingService,
                               MessageRecordingService messageRecordingService,
                               MutationRateLimiter mutationRateLimiter)
    {
        mRecordingService = Objects.requireNonNull(recordingService, "recordingService");
        mMessageRecordingService = Objects.requireNonNull(messageRecordingService, "messageRecordingService");
        mMutationRateLimiter = Objects.requireNonNull(mutationRateLimiter, "mutationRateLimiter");
    }

    @GetMapping
    @Operation(summary = "List all audio recordings")
    public List<RecordingDTO> listRecordings()
    {
        return mRecordingService.listRecordings();
    }

    @GetMapping(value = "/{fileName}", produces = {"audio/mpeg", "audio/wav", MediaType.APPLICATION_OCTET_STREAM_VALUE})
    @Operation(summary = "Download a recording file")
    public ResponseEntity<StreamingResponseBody> downloadRecording(@PathVariable String fileName)
    {
        Path path = mRecordingService.getRecordingPath(fileName);
        MediaType contentType = resolveRecordingMediaType(fileName);
        long contentLength;

        try
        {
            contentLength = Files.size(path);
        }
        catch(IOException e)
        {
            throw new UncheckedIOException("Failed to determine recording size for " + fileName, e);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        headers.setContentType(contentType);
        headers.setContentLength(contentLength);

        StreamingResponseBody body = (OutputStream out) -> Files.copy(path, out);

        return ResponseEntity.ok().headers(headers).body(body);
    }

    @DeleteMapping("/{fileName}")
    @Operation(summary = "Delete a recording file")
    public ResponseEntity<Void> deleteRecording(@PathVariable String fileName, HttpServletRequest request)
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        mRecordingService.deleteRecording(fileName);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/decode", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Decode a binary recording (.bits) file")
    public ResponseEntity<List<DecodedMessageDTO>> decode(
            @RequestParam("file") MultipartFile file,
            @RequestParam("protocol") String protocol,
            HttpServletRequest request) throws IOException
    {
        if(!mMutationRateLimiter.tryAcquire(request))
        {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        if(file.isEmpty())
        {
            return ResponseEntity.badRequest().build();
        }

        if(file.getSize() > MAX_DECODE_UPLOAD_BYTES)
        {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }

        Path tempFile = Files.createTempFile("sdrtrunk-decode-", ".bits");
        try
        {
            file.transferTo(tempFile);
            List<DecodedMessageDTO> messages = mMessageRecordingService.decode(tempFile, protocol);
            return ResponseEntity.ok(messages);
        }
        finally
        {
            Files.deleteIfExists(tempFile);
        }
    }

    private static MediaType resolveRecordingMediaType(String fileName)
    {
        String lower = fileName.toLowerCase();

        if(lower.endsWith(".mp3"))
        {
            return MediaType.parseMediaType("audio/mpeg");
        }
        if(lower.endsWith(".wav"))
        {
            return MediaType.parseMediaType("audio/wav");
        }
        if(lower.endsWith(".bits"))
        {
            return MediaType.APPLICATION_OCTET_STREAM;
        }

        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
