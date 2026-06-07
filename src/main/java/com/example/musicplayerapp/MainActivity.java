package com.example.musicplayerapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GestureDetectorCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.musicplayerapp.databinding.ActivityMainBinding;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements SongAdapter.OnItemClickListener {
    private ActivityMainBinding binding;
    private final List<Song> songList = new ArrayList<>();      // повний список
    private final List<Song> filteredList = new ArrayList<>();  // відфільтрований

    private SongAdapter adapter;

    private static int lastPlayedIndex = -1;
    private static List<Song> lastSongList = null;

    private static final int SWIPE_THRESHOLD = 100;
    private static final int SWIPE_VELOCITY_THRESHOLD = 100;
    private GestureDetectorCompat gestureDetector;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    loadSongs();
                } else {
                    Toast.makeText(this, "Доступ до файлів заборонено", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.recycleVievSongs.setLayoutManager(new LinearLayoutManager(this));

        gestureDetector = new GestureDetectorCompat(this, new SwipeGestureListener());
        binding.getRoot().setOnTouchListener((v, event) -> gestureDetector.onTouchEvent(event));

        binding.btnBackToPlayer.setOnClickListener(v -> goToPlayer());

        // ─── Кнопка «Статистика» ──────────────────────────────────────
        binding.btnStats.setOnClickListener(v ->
                startActivity(new Intent(this, StatsActivity.class)));

        // ─── Пошук ───────────────────────────────────────────────────
        binding.searchSongs.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterSongs(s.toString());
            }
        });

        checkPermissionAndLoadSongs();
    }

    // ─── Фільтрація списку ────────────────────────────────────────────────
    private void filterSongs(String query) {
        String q = query.trim().toLowerCase();
        filteredList.clear();
        if (q.isEmpty()) {
            filteredList.addAll(songList);
        } else {
            for (Song song : songList) {
                if (song.getTitle().toLowerCase().contains(q)
                        || song.getArtist().toLowerCase().contains(q)) {
                    filteredList.add(song);
                }
            }
        }
        adapter.notifyDataSetChanged();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateBackToPlayerBtn();
    }

    private void updateBackToPlayerBtn() {
        binding.btnBackToPlayer.setVisibility(
                (lastPlayedIndex >= 0 && lastSongList != null && !lastSongList.isEmpty())
                        ? android.view.View.VISIBLE
                        : android.view.View.GONE
        );
    }

    private void goToPlayer() {
        if (lastSongList == null || lastPlayedIndex < 0) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    private class SwipeGestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2,
                               float velocityX, float velocityY) {
            if (e1 == null || e2 == null) return false;
            float dX = e2.getX() - e1.getX();
            float dY = e2.getY() - e1.getY();
            if (Math.abs(dX) > Math.abs(dY)
                    && dX < -SWIPE_THRESHOLD
                    && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                goToPlayer();
                return true;
            }
            return false;
        }
    }

    private void checkPermissionAndLoadSongs() {
        String permission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            loadSongs();
        } else {
            requestPermissionLauncher.launch(permission);
        }
    }

    private List<Song> getSongs() {
        List<Song> songs = new ArrayList<>();
        Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String sortOrder = MediaStore.Audio.Media.TITLE + " ASC";
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, sortOrder)) {
            if (cursor != null) {
                int idColumn     = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
                int titleColumn  = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
                int artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
                int dataColumn   = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA);
                int albumIdColumn= cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID);
                while (cursor.moveToNext()) {
                    long id      = cursor.getLong(idColumn);
                    String title = cursor.getString(titleColumn);
                    String artist= cursor.getString(artistColumn);
                    String data  = cursor.getString(dataColumn);
                    long albumId = cursor.getLong(albumIdColumn);
                    songs.add(new Song(id, title, artist, data, albumId));
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return songs;
    }

    private void loadSongs() {
        MediaScannerConnection.scanFile(
                this,
                new String[]{android.os.Environment.getExternalStoragePublicDirectory(
                        android.os.Environment.DIRECTORY_MUSIC).getAbsolutePath()},
                null,
                (path, uri) -> runOnUiThread(() -> {
                    songList.clear();
                    songList.addAll(getSongs());

                    filteredList.clear();
                    filteredList.addAll(songList);

                    // Зберігаємо поточний пошуковий запит при оновленні
                    String currentQuery = binding.searchSongs.getText().toString();
                    if (!currentQuery.isEmpty()) {
                        filterSongs(currentQuery);
                    }

                    adapter = new SongAdapter(filteredList, this);
                    binding.recycleVievSongs.setAdapter(adapter);
                })
        );
    }

    @Override
    public void onItemClick(int position) {
        // position відповідає filteredList → шукаємо реальний індекс у songList
        Song clicked = filteredList.get(position);
        int realIndex = songList.indexOf(clicked);
        if (realIndex < 0) realIndex = position;

        lastPlayedIndex = realIndex;
        lastSongList = new ArrayList<>(songList);

        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putParcelableArrayListExtra("SONG_LIST", new ArrayList<>(songList));
        intent.putExtra("SONG_INDEX", realIndex);
        intent.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
    }

    public static void updateLastPlayed(int index, List<Song> songs) {
        lastPlayedIndex = index;
        lastSongList = songs != null ? new ArrayList<>(songs) : null;
    }
}