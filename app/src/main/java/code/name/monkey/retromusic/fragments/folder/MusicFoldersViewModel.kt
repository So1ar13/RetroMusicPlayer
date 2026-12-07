/*
 * Copyright (c) 2020 Hemanth Savarla.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 */
package code.name.monkey.retromusic.fragments.folder

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.repository.SongRepository
import code.name.monkey.retromusic.util.PreferenceUtil
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MusicFoldersViewModel(
    private val songRepository: SongRepository,
) : ViewModel() {

    sealed class Level {
        data object Roots : Level()
        data class Children(val rootPath: String, val title: String) : Level()
        data class Songs(
            val folderPath: String,
            val title: String,
            val directOnly: Boolean,
        ) : Level()
    }

    data class Ui(
        val level: Level,
        val entries: List<MusicFolderEntry>,
        val songs: List<Song>,
    )

    private val backStack = ArrayDeque<Level>()
    private var allSongs: List<Song> = emptyList()
    private val _ui = MutableLiveData<Ui>()
    val ui: LiveData<Ui> = _ui

    val isAtRoots: Boolean
        get() = backStack.isEmpty()

    init {
        publish()
    }

    fun refresh() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { songRepository.songs() }.getOrDefault(emptyList())
            }
            allSongs = loaded
            publish()
        }
    }

    fun open(entry: MusicFolderEntry) {
        when (val level = current()) {
            Level.Roots -> {
                if (entry.childFolderCount == 0 && entry.songCount > 0) {
                    backStack.addLast(Level.Songs(entry.path, entry.name, directOnly = false))
                } else {
                    backStack.addLast(Level.Children(entry.path, entry.name))
                }
            }

            is Level.Children -> {
                val title = if (entry.directOnly) level.title else entry.name
                backStack.addLast(Level.Songs(entry.path, title, entry.directOnly))
            }

            is Level.Songs -> return
        }
        publish()
    }

    fun back(): Boolean {
        if (backStack.isEmpty()) {
            return false
        }
        backStack.removeLast()
        publish()
        return true
    }

    fun addFolder(file: File): Boolean {
        val added = PreferenceUtil.addMusicFolder(file)
        publish()
        return added
    }

    fun removeFolder(path: String) {
        PreferenceUtil.removeMusicFolder(path)
        publish()
    }

    private fun current(): Level = backStack.lastOrNull() ?: Level.Roots

    private fun publish() {
        val level = current()
        val entries: List<MusicFolderEntry>
        val songs: List<Song>
        when (level) {
            Level.Roots -> {
                entries = MusicFolderIndexer.roots(PreferenceUtil.musicFolderPaths, allSongs)
                songs = emptyList()
            }

            is Level.Children -> {
                entries = MusicFolderIndexer.children(level.rootPath, allSongs)
                songs = emptyList()
            }

            is Level.Songs -> {
                entries = emptyList()
                songs = MusicFolderIndexer.songsIn(level.folderPath, allSongs, level.directOnly)
            }
        }
        _ui.value = Ui(level, entries, songs)
    }
}
