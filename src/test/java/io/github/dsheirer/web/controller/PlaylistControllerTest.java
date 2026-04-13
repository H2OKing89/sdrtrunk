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
 * *****************************************************************************
 */

package io.github.dsheirer.web.controller;

import io.github.dsheirer.web.dto.PlaylistFileDTO;
import io.github.dsheirer.web.exception.GlobalExceptionHandler;
import io.github.dsheirer.web.security.MutationRateLimiter;
import io.github.dsheirer.web.service.PlaylistService;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlaylistControllerTest
{
    private PlaylistService mMockPlaylistService;
    private MutationRateLimiter mMockMutationRateLimiter;
    private MockMvc mMvc;

    @BeforeEach
    void setUp()
    {
        mMockPlaylistService = mock(PlaylistService.class);
        mMockMutationRateLimiter = mock(MutationRateLimiter.class);
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(true);

        mMvc = MockMvcBuilders
                .standaloneSetup(new PlaylistController(mMockPlaylistService, mMockMutationRateLimiter))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void switchActivePlaylist_blankName_returns422ProblemDetail() throws Exception
    {
        mMvc.perform(post("/api/v1/playlists/active")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"   "}
                                """))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("Validation failed"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        verifyNoInteractions(mMockPlaylistService);
    }

    @Test
    void clonePlaylist_blankSourceName_treatedAsAbsent() throws Exception
    {
        when(mMockPlaylistService.clonePlaylist(null, "copy"))
                .thenReturn(new PlaylistFileDTO("copy.xml", "/tmp/copy.xml", false));

        mMvc.perform(post("/api/v1/playlists/clone")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"copy","sourceName":"   "}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("copy.xml"));

        verify(mMockPlaylistService).clonePlaylist(null, "copy");
    }

    @Test
    void clonePlaylist_success_returns201() throws Exception
    {
        when(mMockPlaylistService.clonePlaylist("default.xml", "copy"))
                .thenReturn(new PlaylistFileDTO("copy.xml", "/tmp/copy.xml", false));

        mMvc.perform(post("/api/v1/playlists/clone")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"copy","sourceName":"default.xml"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("copy.xml"));

        verify(mMockPlaylistService).clonePlaylist("default.xml", "copy");
    }

    @Test
    void switchActivePlaylist_success_returns200() throws Exception
    {
        when(mMockPlaylistService.switchActivePlaylist("default.xml"))
                .thenReturn(new PlaylistFileDTO("default.xml", "/tmp/default.xml", true));

        mMvc.perform(post("/api/v1/playlists/active")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"default.xml"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("default.xml"))
                .andExpect(jsonPath("$.active").value(true));

        verify(mMockPlaylistService).switchActivePlaylist("default.xml");
    }

    @Test
    void switchActivePlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/playlists/active")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"default.xml"}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockPlaylistService);
    }

    @Test
    void createPlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/playlists")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"new-playlist"}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockPlaylistService);
    }

        @Test
        void registerPlaylist_returns429_whenRateLimited() throws Exception
        {
                when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

                mMvc.perform(post("/api/v1/playlists/register")
                                                .accept(MediaType.APPLICATION_JSON)
                                                .contentType(MediaType.APPLICATION_JSON_VALUE)
                                                .content("""
                                                                {"path":"/tmp/existing.xml"}
                                                                """))
                                .andExpect(status().isTooManyRequests());

                verifyNoInteractions(mMockPlaylistService);
        }

    @Test
    void clonePlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(post("/api/v1/playlists/clone")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"copy","sourceName":"default.xml"}
                                """))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockPlaylistService);
    }

    @Test
    void deletePlaylist_returns429_whenRateLimited() throws Exception
    {
        when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

        mMvc.perform(delete("/api/v1/playlists/{name}", "default.xml")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests());

        verifyNoInteractions(mMockPlaylistService);
    }

        @Test
        void removeKnownPlaylist_returns429_whenRateLimited() throws Exception
        {
                when(mMockMutationRateLimiter.tryAcquire(any())).thenReturn(false);

                mMvc.perform(delete("/api/v1/playlists/{name}/known", "default.xml")
                                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isTooManyRequests());

                verifyNoInteractions(mMockPlaylistService);
        }

    @Test
    void switchActivePlaylist_ioFailure_returns500ProblemDetail() throws Exception
    {
        when(mMockPlaylistService.switchActivePlaylist("default.xml"))
                .thenThrow(new IOException("disk unavailable"));

        mMvc.perform(post("/api/v1/playlists/active")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"default.xml"}
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Unable to switch active playlist: disk unavailable"));
    }

    @Test
    void deletePlaylist_blankName_returns400ProblemDetail() throws Exception
    {
        mMvc.perform(delete("/api/v1/playlists/{name}", "   ")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("name must not be blank"));

        verifyNoInteractions(mMockPlaylistService);
    }

    @Test
    void createPlaylist_success_returns201() throws Exception
    {
        when(mMockPlaylistService.createPlaylist("new-playlist"))
                .thenReturn(new PlaylistFileDTO("new-playlist.xml", "/tmp/new-playlist.xml", false));

        mMvc.perform(post("/api/v1/playlists")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON_VALUE)
                        .content("""
                                {"name":"new-playlist"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("new-playlist.xml"));

        verify(mMockPlaylistService).createPlaylist("new-playlist");
    }

        @Test
        void registerPlaylist_success_returns201() throws Exception
        {
                when(mMockPlaylistService.registerPlaylist("/tmp/existing.xml"))
                                .thenReturn(new PlaylistFileDTO("existing.xml", "/tmp/existing.xml", false));

                mMvc.perform(post("/api/v1/playlists/register")
                                                .accept(MediaType.APPLICATION_JSON)
                                                .contentType(MediaType.APPLICATION_JSON_VALUE)
                                                .content("""
                                                                {"path":"/tmp/existing.xml"}
                                                                """))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.name").value("existing.xml"));

                verify(mMockPlaylistService).registerPlaylist("/tmp/existing.xml");
        }

        @Test
        void removeKnownPlaylist_success_returns204() throws Exception
        {
                mMvc.perform(delete("/api/v1/playlists/{name}/known", "default.xml")
                                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isNoContent());

                verify(mMockPlaylistService).removeKnownPlaylist("default.xml");
        }
}
