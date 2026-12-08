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

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import code.name.monkey.appthemehelper.ThemeStore
import code.name.monkey.appthemehelper.common.ATHToolbarActivity
import code.name.monkey.appthemehelper.util.ATHUtil
import code.name.monkey.appthemehelper.util.ToolbarContentTintHelper
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.adapter.MusicFolderAdapter
import code.name.monkey.retromusic.adapter.song.SongAdapter
import code.name.monkey.retromusic.databinding.FragmentMusicFoldersBinding
import code.name.monkey.retromusic.databinding.ItemMusicFolderSongHeaderBinding
import code.name.monkey.retromusic.dialogs.BlacklistFolderChooserDialog
import code.name.monkey.retromusic.extensions.colorButtons
import code.name.monkey.retromusic.extensions.isColorLight
import code.name.monkey.retromusic.extensions.materialDialog
import code.name.monkey.retromusic.extensions.showToast
import code.name.monkey.retromusic.extensions.surfaceColor
import code.name.monkey.retromusic.fragments.base.AbsMainActivityFragment
import code.name.monkey.retromusic.helper.MusicPlayerRemote
import code.name.monkey.retromusic.interfaces.IMainActivityFragmentCallbacks
import code.name.monkey.retromusic.util.MusicUtil
import code.name.monkey.retromusic.util.PreferenceUtil
import java.io.File
import org.koin.androidx.viewmodel.ext.android.viewModel

class MusicFoldersFragment : AbsMainActivityFragment(R.layout.fragment_music_folders),
    BlacklistFolderChooserDialog.FolderCallback, IMainActivityFragmentCallbacks {

    private val viewModel by viewModel<MusicFoldersViewModel>()
    private var _binding: FragmentMusicFoldersBinding? = null
    private val binding get() = _binding!!
    private lateinit var folderAdapter: MusicFolderAdapter
    private lateinit var songAdapter: SongAdapter
    private lateinit var songListAdapter: ConcatAdapter
    private var headerBinding: ItemMusicFolderSongHeaderBinding? = null
    private var collapseTitle = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentMusicFoldersBinding.bind(view)
        mainActivity.setSupportActionBar(binding.toolbar)
        binding.toolbar.setNavigationOnClickListener {
            viewModel.back()
        }
        folderAdapter = MusicFolderAdapter(
            onClick = { entry -> viewModel.open(entry) },
            onRemove = { entry -> confirmRemove(entry) },
        )
        songAdapter = SongAdapter(requireActivity(), ArrayList(), R.layout.item_list)
        songListAdapter = ConcatAdapter(
            ConcatAdapter.Config.Builder()
                .setStableIdMode(ConcatAdapter.Config.StableIdMode.ISOLATED_STABLE_IDS)
                .build(),
            SongHeaderAdapter { ready ->
                headerBinding = ready
                ready.playButton.setOnClickListener { play(shuffle = false) }
                ready.shuffleButton.setOnClickListener { play(shuffle = true) }
                ready.createPlaylistButton.setOnClickListener { createPlaylist() }
                bindSongHeader()
            },
            songAdapter,
        )
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = folderAdapter
        binding.recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updateCollapsedTitle()
            }
        })
        binding.addFolderButton.setOnClickListener { showFolderChooser() }
        libraryViewModel.getFabMargin().observe(viewLifecycleOwner) { margin ->
            binding.recyclerView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = margin
            }
        }
        viewModel.ui.observe(viewLifecycleOwner) { render(it) }
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!handleBackPress()) {
                        remove()
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )
        (childFragmentManager.findFragmentByTag(FOLDER_CHOOSER) as? BlacklistFolderChooserDialog)
            ?.setCallback(this)
    }

    override fun handleBackPress(): Boolean = viewModel.back()

    override fun onResume() {
        super.onResume()
        styleSongHeader()
        viewModel.refresh()
    }

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.menu_music_folders, menu)
        ToolbarContentTintHelper.handleOnCreateOptionsMenu(
            requireContext(),
            binding.toolbar,
            menu,
            ATHToolbarActivity.getToolbarBackgroundColor(binding.toolbar)
        )
    }

    override fun onPrepareMenu(menu: Menu) {
        val atRoots = viewModel.isAtRoots
        menu.findItem(R.id.action_add_music_folder)?.isVisible = atRoots
        menu.findItem(R.id.action_browse_files)?.isVisible = atRoots
        ToolbarContentTintHelper.handleOnPrepareOptionsMenu(requireActivity(), binding.toolbar)
    }

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_add_music_folder -> {
                showFolderChooser()
                true
            }

            R.id.action_browse_files -> {
                findNavController().navigate(R.id.fileBrowserFragment, null, navOptions)
                true
            }

            else -> false
        }
    }

    override fun onFolderSelection(context: Context, folder: File) {
        if (!isAdded) {
            return
        }
        val added = viewModel.addFolder(folder)
        showToast(
            if (added) {
                getString(R.string.music_folder_added, folder.name)
            } else {
                getString(R.string.music_folder_exists)
            }
        )
    }

    override fun onDestroyView() {
        headerBinding = null
        super.onDestroyView()
        _binding = null
    }

    private fun render(state: MusicFoldersViewModel.Ui) {
        val showSongs = state.level is MusicFoldersViewModel.Level.Songs
        val enteringSongs = showSongs && !collapseTitle
        collapseTitle = showSongs
        if (enteringSongs) {
            binding.recyclerView.scrollToPosition(0)
        }
        val atRoots = state.level is MusicFoldersViewModel.Level.Roots
        if (atRoots) {
            binding.toolbar.navigationIcon = null
        } else if (binding.toolbar.navigationIcon == null) {
            binding.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
        }
        binding.toolbar.title = when (val level = state.level) {
            MusicFoldersViewModel.Level.Roots -> getString(R.string.folders)
            is MusicFoldersViewModel.Level.Children -> level.title
            is MusicFoldersViewModel.Level.Songs -> level.title
        }
        updateCollapsedTitle()
        if (showSongs) {
            if (binding.recyclerView.adapter !== songListAdapter) {
                binding.recyclerView.adapter = songListAdapter
            }
            songAdapter.swapDataSet(state.songs)
            bindSongHeader()
        } else if (binding.recyclerView.adapter !== folderAdapter) {
            binding.recyclerView.adapter = folderAdapter
        }
        if (!showSongs) {
            folderAdapter.submit(state.entries)
        }
        val empty = if (showSongs) state.songs.isEmpty() else state.entries.isEmpty()
        binding.empty.isVisible = empty
        binding.emptyText.text = if (state.level is MusicFoldersViewModel.Level.Roots) {
            getString(R.string.music_folders_empty)
        } else {
            getString(R.string.no_songs)
        }
        binding.addFolderButton.isVisible = empty && state.level is MusicFoldersViewModel.Level.Roots
        activity?.invalidateOptionsMenu()
        binding.recyclerView.post {
            if (_binding != null) {
                updateCollapsedTitle()
            }
        }
    }

    private fun bindSongHeader() {
        val header = headerBinding ?: return
        val state = viewModel.ui.value ?: return
        val level = state.level as? MusicFoldersViewModel.Level.Songs ?: return
        header.headerTitle.text = level.title
        header.headerMeta.text = MusicUtil.getPlaylistInfoString(requireContext(), state.songs)
        header.headerPath.text = level.folderPath
        header.headerIcon.setImageResource(
            if (level.directOnly) R.drawable.ic_audiotrack else R.drawable.ic_folder
        )
        val enabled = state.songs.isNotEmpty()
        header.playButton.isEnabled = enabled
        header.shuffleButton.isEnabled = enabled
        header.createPlaylistButton.isEnabled = enabled
        styleSongHeader()
    }

    private fun updateCollapsedTitle() {
        if (_binding == null) {
            return
        }
        val header = headerBinding?.root
        if (!collapseTitle || header == null) {
            header?.alpha = 1f
            setToolbarTitleAlpha(1f)
            return
        }
        val layoutManager = binding.recyclerView.layoutManager as? LinearLayoutManager
        val onScreen = header.parent != null && layoutManager?.findViewByPosition(0) === header
        if (!onScreen || header.height == 0) {
            val scrolledPast = (layoutManager?.findFirstVisibleItemPosition() ?: 0) > 0
            setToolbarTitleAlpha(if (scrolledPast) 1f else 0f)
            return
        }
        val fraction = ((-header.top).toFloat() / header.height).coerceIn(0f, 1f)
        header.alpha = 1f - fraction
        setToolbarTitleAlpha(fraction)
    }

    private fun setToolbarTitleAlpha(alpha: Float) {
        val title = toolbarTitleView()
        if (title == null) {
            binding.toolbar.post {
                if (_binding != null) {
                    toolbarTitleView()?.alpha = alpha
                }
            }
            return
        }
        title.alpha = alpha
    }

    private fun toolbarTitleView(): TextView? {
        for (index in 0 until binding.toolbar.childCount) {
            val child = binding.toolbar.getChildAt(index)
            if (child is TextView) {
                return child
            }
        }
        return null
    }

    private fun styleSongHeader() {
        val header = headerBinding ?: return
        val context = requireContext()
        val accent = ThemeStore.accentColor(context)
        val surface = context.surfaceColor()
        val onSurface = ATHUtil.resolveColor(context, android.R.attr.textColorPrimary, Color.BLACK)
        val iconColor = readableAccent(accent, surface)
        val wash = ColorUtils.setAlphaComponent(accent, if (surface.isColorLight) 0x18 else 0x2E)
        val iconWell = ColorUtils.setAlphaComponent(iconColor, if (surface.isColorLight) 0x22 else 0x33)
        header.songHeader.setCardBackgroundColor(wash)
        header.headerIconBackground.setCardBackgroundColor(iconWell)
        ImageViewCompat.setImageTintList(header.headerIcon, ColorStateList.valueOf(iconColor))
        val label = enabledColors(onSurface)
        val icons = enabledColors(iconColor)
        val tile = ColorStateList.valueOf(surface)
        listOf(header.playButton, header.shuffleButton, header.createPlaylistButton).forEach { button ->
            button.iconTint = icons
            button.setTextColor(label)
            button.backgroundTintList = tile
        }
    }

    private fun readableAccent(accent: Int, surface: Int): Int {
        if (ColorUtils.calculateContrast(accent, surface) >= 3.0) {
            return accent
        }
        val toward = if (surface.isColorLight) Color.BLACK else Color.WHITE
        return ColorUtils.blendARGB(accent, toward, 0.55f)
    }

    private fun enabledColors(color: Int): ColorStateList {
        return ColorStateList(
            arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(ColorUtils.setAlphaComponent(color, 0x61), color)
        )
    }

    private fun play(shuffle: Boolean) {
        val songs = songAdapter.dataSet
        if (songs.isEmpty()) {
            return
        }
        if (shuffle) {
            MusicPlayerRemote.openAndShuffleQueue(songs, true)
        } else {
            MusicPlayerRemote.openQueue(songs, 0, true)
        }
    }

    private fun createPlaylist() {
        val songs = songAdapter.dataSet
        val title = (viewModel.ui.value?.level as? MusicFoldersViewModel.Level.Songs)?.title
        if (songs.isEmpty() || title.isNullOrBlank()) {
            return
        }
        libraryViewModel.addToPlaylist(requireContext(), title, songs)
    }

    private fun confirmRemove(entry: MusicFolderEntry) {
        materialDialog(R.string.remove_music_folder)
            .setMessage(getString(R.string.remove_music_folder_message, entry.name))
            .setPositiveButton(R.string.remove_action) { _, _ ->
                viewModel.removeFolder(entry.path)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .create()
            .colorButtons()
            .show()
    }

    private fun showFolderChooser() {
        val dialog = BlacklistFolderChooserDialog.create(PreferenceUtil.startDirectory.path)
        dialog.setCallback(this)
        dialog.show(childFragmentManager, FOLDER_CHOOSER)
    }

    companion object {
        private const val FOLDER_CHOOSER = "MUSIC_FOLDER_CHOOSER"
    }

    private class SongHeaderAdapter(
        private val onReady: (ItemMusicFolderSongHeaderBinding) -> Unit,
    ) : RecyclerView.Adapter<SongHeaderAdapter.Holder>() {

        init {
            setHasStableIds(true)
        }

        override fun getItemCount(): Int = 1

        override fun getItemId(position: Int): Long = 1L

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val binding = ItemMusicFolderSongHeaderBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
            return Holder(binding)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.binding.root.alpha = 1f
            onReady(holder.binding)
        }

        class Holder(val binding: ItemMusicFolderSongHeaderBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
