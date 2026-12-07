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

import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.util.FileUtil
import java.io.File
import java.text.Collator
import java.util.Locale

data class MusicFolderEntry(
    val path: String,
    val name: String,
    val songCount: Int,
    val childFolderCount: Int,
    val directOnly: Boolean,
    val removable: Boolean,
)

object MusicFolderIndexer {

    fun roots(paths: Set<String>, songs: List<Song>): List<MusicFolderEntry> {
        val collator = Collator.getInstance()
        return paths.map { path ->
            val normalized = normalize(path)
            val kids = children(normalized, songs)
            MusicFolderEntry(
                path = normalized,
                name = File(normalized).name.ifBlank { normalized },
                songCount = kids.sumOf { it.songCount },
                childFolderCount = kids.count { !it.directOnly },
                directOnly = false,
                removable = true,
            )
        }.sortedWith { left, right -> collator.compare(left.name, right.name) }
    }

    fun children(rootPath: String, songs: List<Song>): List<MusicFolderEntry> {
        val root = normalize(rootPath)
        val prefix = "$root/"
        val groups = linkedMapOf<String, ChildAccum>()
        var direct = 0
        for (song in songs) {
            val data = slash(song.data)
            if (!data.startsWith(prefix, ignoreCase = true)) {
                continue
            }
            val rest = data.substring(prefix.length)
            val slashIndex = rest.indexOf('/')
            if (slashIndex < 0) {
                direct++
                continue
            }
            val name = rest.substring(0, slashIndex)
            if (name.isEmpty()) {
                continue
            }
            val key = name.lowercase(Locale.ROOT)
            val existing = groups[key]
            if (existing == null) {
                groups[key] = ChildAccum(name, 1)
            } else {
                existing.count++
            }
        }
        val collator = Collator.getInstance()
        val result = ArrayList<MusicFolderEntry>(groups.size + 1)
        if (direct > 0) {
            result.add(
                MusicFolderEntry(
                    path = root,
                    name = "",
                    songCount = direct,
                    childFolderCount = 0,
                    directOnly = true,
                    removable = false,
                )
            )
        }
        groups.values.sortedWith { left, right ->
            collator.compare(left.displayName, right.displayName)
        }.forEach { child ->
            result.add(
                MusicFolderEntry(
                    path = "$root/${child.displayName}",
                    name = child.displayName,
                    songCount = child.count,
                    childFolderCount = 0,
                    directOnly = false,
                    removable = false,
                )
            )
        }
        return result
    }

    fun songsIn(folderPath: String, songs: List<Song>, directOnly: Boolean): List<Song> {
        val folder = normalize(folderPath)
        val collator = Collator.getInstance()
        return songs.filter { song ->
            val data = slash(song.data)
            if (data.isEmpty()) {
                return@filter false
            }
            if (directOnly) {
                data.substringBeforeLast('/', "").equals(folder, ignoreCase = true)
            } else {
                data.startsWith("$folder/", ignoreCase = true)
            }
        }.sortedWith { left, right ->
            val byTitle = collator.compare(left.title, right.title)
            if (byTitle != 0) byTitle else left.data.compareTo(right.data, ignoreCase = true)
        }
    }

    fun normalize(path: String): String {
        return slash(FileUtil.safeGetCanonicalPath(File(path)))
    }

    private fun slash(path: String): String {
        return path.replace('\\', '/').trimEnd('/')
    }

    private class ChildAccum(val displayName: String, var count: Int)
}
