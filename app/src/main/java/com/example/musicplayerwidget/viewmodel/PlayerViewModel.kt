package com.example.musicplayerwidget.viewmodel

import android.app.Application
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.musicplayerwidget.data.model.Song
import com.example.musicplayerwidget.data.repository.MusicPlayerStateRepository
import com.example.musicplayerwidget.data.repository.SongRepository
import com.example.musicplayerwidget.syncPlayerState
import kotlinx.coroutines.launch

/**
 * Das ViewModel verwaltet den Zustand des Musik-Players. Quelle der Wahrheit ist
 * [MusicPlayerStateRepository]; Änderungen aus dem Widget werden über dessen StateFlows
 * live übernommen, Änderungen aus der App per [syncPlayerState] an alle Widgets verteilt.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val songs = SongRepository.getAllSongs()

    private val _currentSongIndex = mutableIntStateOf(0)
    val currentSongIndex: State<Int> = _currentSongIndex

    private val _isPlaying = mutableStateOf(false)
    val isPlaying: State<Boolean> = _isPlaying

    private val _currentPosition = mutableIntStateOf(0)
    val currentPosition: State<Int> = _currentPosition

    init {
        MusicPlayerStateRepository.refresh(application)
        viewModelScope.launch {
            MusicPlayerStateRepository.songIndex.collect { index ->
                if (index != _currentSongIndex.intValue) _currentPosition.intValue = 0
                _currentSongIndex.intValue = index
            }
        }
        viewModelScope.launch {
            MusicPlayerStateRepository.isPlaying.collect { _isPlaying.value = it }
        }
    }

    /**
     * Liefert das aktuell ausgewählte [Song]-Objekt oder null, wenn keine Songs vorhanden sind.
     */
    val currentSong: Song?
        get() = songs.getOrNull(_currentSongIndex.intValue) ?: songs.firstOrNull()

    /**
     * Schaltet den Wiedergabestatus um und aktualisiert App und Widget.
     */
    fun playPause() {
        sync(_currentSongIndex.intValue, !_isPlaying.value)
    }

    /**
     * Springt zum nächsten Song und aktualisiert App und Widget.
     */
    fun nextSong() {
        if (songs.isEmpty()) return
        sync((_currentSongIndex.intValue + 1).mod(songs.size), _isPlaying.value)
    }

    /**
     * Springt zum vorherigen Song und aktualisiert App und Widget.
     */
    fun previousSong() {
        if (songs.isEmpty()) return
        sync((_currentSongIndex.intValue - 1).mod(songs.size), _isPlaying.value)
    }

    /**
     * Setzt die aktuelle Abspielposition in Sekunden.
     */
    fun seekTo(position: Int) {
        _currentPosition.intValue = position
    }

    private fun sync(index: Int, playing: Boolean) {
        viewModelScope.launch {
            try {
                syncPlayerState(getApplication(), index, playing)
            } catch (_: Exception) {}
        }
    }
}
