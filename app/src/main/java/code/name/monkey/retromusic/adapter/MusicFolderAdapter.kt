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
package code.name.monkey.retromusic.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.extensions.colorControlNormal
import code.name.monkey.retromusic.fragments.folder.MusicFolderEntry
import code.name.monkey.retromusic.util.MusicUtil

class MusicFolderAdapter(
    private val onClick: (MusicFolderEntry) -> Unit,
    private val onRemove: (MusicFolderEntry) -> Unit,
) : RecyclerView.Adapter<MusicFolderAdapter.ViewHolder>() {

    private val entries = ArrayList<MusicFolderEntry>()

    fun submit(items: List<MusicFolderEntry>) {
        entries.clear()
        entries.addAll(items)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_list, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(entries[position])
    }

    override fun getItemCount(): Int = entries.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val title: TextView = itemView.findViewById(R.id.title)
        private val text: TextView = itemView.findViewById(R.id.text)
        private val image: ImageView = itemView.findViewById(R.id.image)
        private val menu: View = itemView.findViewById(R.id.menu)

        fun bind(entry: MusicFolderEntry) {
            val context = itemView.context
            title.text = if (entry.directOnly) {
                context.getString(R.string.songs_in_this_folder)
            } else {
                entry.name
            }
            text.text = subtitle(entry)
            image.setImageResource(
                if (entry.directOnly) R.drawable.ic_audiotrack else R.drawable.ic_folder
            )
            ImageViewCompat.setImageTintList(
                image,
                ColorStateList.valueOf(context.colorControlNormal())
            )
            menu.isVisible = entry.removable
            menu.setOnClickListener { onRemove(entry) }
            itemView.setOnClickListener { onClick(entry) }
        }

        private fun subtitle(entry: MusicFolderEntry): String {
            val context = itemView.context
            val songs = MusicUtil.getSongCountString(context, entry.songCount)
            return when {
                entry.removable && entry.childFolderCount > 0 -> {
                    context.getString(R.string.music_folder_summary, songs, entry.childFolderCount)
                }

                entry.removable && entry.songCount == 0 -> entry.path
                else -> songs
            }
        }
    }
}
