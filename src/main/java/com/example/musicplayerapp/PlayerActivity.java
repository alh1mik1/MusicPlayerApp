package com.example.musicplayerapp;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.audiofx.Visualizer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GestureDetectorCompat;

import com.bumptech.glide.Glide;
import com.example.musicplayerapp.databinding.ActivityPlayerBinding;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class PlayerActivity extends AppCompatActivity {

    private ActivityPlayerBinding binding;
    private MediaPlayer mediaPlayer;
    private Visualizer visualizer;
    private List<Song> songList;
    private int currentIndex = 0;

    // ─── Режим повтору ────────────────────────────────────────────────────
    private boolean isRepeat = false;

    // ─── Статистика ───────────────────────────────────────────────────────
    private StatsManager statsManager;
    /**
     * Мінімальна кількість мілісекунд прослуховування,
     * після якої зараховується одне відтворення (~20 секунд).
     */
    private static final int MIN_LISTEN_MS = 20_000;
    private long listenStartMs = 0;      // коли почали грати поточний трек
    private long accumulatedMs = 0;      // накопичений час (після паузи / resume)
    private boolean statsCounted = false; // чи вже зараховано для цього завантаження

    private static final int SWIPE_THRESHOLD = 100;
    private static final int SWIPE_VELOCITY_THRESHOLD = 100;
    private GestureDetectorCompat gestureDetector;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable updateSeekBar = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                int current = mediaPlayer.getCurrentPosition();
                binding.seekBar.setProgress(current);
                binding.textCurrentTime.setText(formatTime(current));
            }
            handler.postDelayed(this, 500);
        }
    };

    private static final int PERMISSION_REQUEST_CODE = 200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPlayerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        statsManager = new StatsManager(this);

        songList = getIntent().getParcelableArrayListExtra("SONG_LIST");
        currentIndex = getIntent().getIntExtra("SONG_INDEX", 0);

        if (songList == null || songList.isEmpty()) {
            Toast.makeText(this, "Немає пісень для відтворення", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        gestureDetector = new GestureDetectorCompat(this, new SwipeGestureListener());
        binding.getRoot().setOnTouchListener((v, event) -> gestureDetector.onTouchEvent(event));

        setupButtons();
        loadSong(currentIndex);
    }

    // ─── Свайп вправо → назад до списку ──────────────────────────────────
    private class SwipeGestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onFling(MotionEvent e1, MotionEvent e2,
                               float velocityX, float velocityY) {
            if (e1 == null || e2 == null) return false;
            float dX = e2.getX() - e1.getX();
            float dY = e2.getY() - e1.getY();
            if (Math.abs(dX) > Math.abs(dY)
                    && dX > SWIPE_THRESHOLD
                    && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                goToMainActivity();
                return true;
            }
            return false;
        }
    }

    private void goToMainActivity() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        startActivity(intent);
        overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
    }

    // ─── Visualizer ───────────────────────────────────────────────────────
    private void setupVisualizer() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST_CODE);
            return;
        }
        releaseVisualizer();
        try {
            visualizer = new Visualizer(mediaPlayer.getAudioSessionId());
            visualizer.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            visualizer.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer v, byte[] w, int sr) {}
                @Override public void onFftDataCapture(Visualizer v, byte[] fft, int sr) {
                    binding.spectrumView.updateFft(fft);
                }
            }, 20000, false, true);
            visualizer.setEnabled(true);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            setupVisualizer();
        }
    }

    private void releaseVisualizer() {
        if (visualizer != null) {
            visualizer.setEnabled(false);
            visualizer.release();
            visualizer = null;
        }
    }

    // ─── Кнопки ───────────────────────────────────────────────────────────
    private void setupButtons() {
        binding.btnBack.setOnClickListener(v -> goToMainActivity());
        binding.btnPlayPause.setOnClickListener(v -> togglePlayPause());

        binding.btnNext.setOnClickListener(v -> {
            currentIndex = (currentIndex + 1) % songList.size();
            loadSong(currentIndex);
        });
        binding.btnPrevious.setOnClickListener(v -> {
            currentIndex = (currentIndex - 1 + songList.size()) % songList.size();
            loadSong(currentIndex);
        });

        binding.btnRepeat.setOnClickListener(v -> {
            isRepeat = !isRepeat;
            binding.btnRepeat.setAlpha(isRepeat ? 1.0f : 0.35f);
            Toast.makeText(this,
                    isRepeat ? "Повтор увімкнено" : "Повтор вимкнено",
                    Toast.LENGTH_SHORT).show();
        });
        binding.btnRepeat.setAlpha(0.35f);

        binding.seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    mediaPlayer.seekTo(progress);
                    binding.textCurrentTime.setText(formatTime(progress));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    // ─── Завантаження треку ───────────────────────────────────────────────
    private void loadSong(int index) {
        Song song = songList.get(index);
        binding.textSongTitle.setText(song.getTitle());
        binding.textArtistName.setText(song.getArtist());

        Uri albumArtUri = ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"), song.getAlbumId());
        Glide.with(this)
                .load(albumArtUri)
                .placeholder(R.drawable.ic_music_note_24)
                .error(R.drawable.ic_music_note_24)
                .into(binding.imageAlbumArt);

        binding.spectrumView.clear();
        releaseAll();

        MainActivity.updateLastPlayed(index, songList);

        // Скидаємо лічильник часу для нового треку
        accumulatedMs = 0;
        statsCounted = false;

        mediaPlayer = new MediaPlayer();
        try {
            mediaPlayer.setDataSource(song.getData());
            mediaPlayer.prepareAsync();
            mediaPlayer.setOnPreparedListener(mp -> {
                binding.seekBar.setMax(mp.getDuration());
                binding.textTotalTime.setText(formatTime(mp.getDuration()));
                binding.seekBar.setProgress(0);
                binding.textCurrentTime.setText("0:00");
                mp.start();
                listenStartMs = System.currentTimeMillis(); // старт відліку
                binding.btnPlayPause.setImageResource(R.drawable.ic_pause);
                handler.post(updateSeekBar);
                setupVisualizer();
            });
            mediaPlayer.setOnCompletionListener(mp -> {
                // Зараховуємо прослуховування при завершенні треку
                countListenIfNeeded(song, true);

                if (isRepeat) {
                    mp.seekTo(0);
                    mp.start();
                    binding.seekBar.setProgress(0);
                    binding.textCurrentTime.setText("0:00");
                    // При повторі — скидаємо для наступного циклу
                    accumulatedMs = 0;
                    statsCounted = false;
                    listenStartMs = System.currentTimeMillis();
                } else {
                    currentIndex = (currentIndex + 1) % songList.size();
                    loadSong(currentIndex);
                }
            });
            mediaPlayer.setOnErrorListener((mp, what, extra) -> {
                Toast.makeText(this, "Помилка відтворення", Toast.LENGTH_SHORT).show();
                return true;
            });
        } catch (IOException e) {
            e.printStackTrace();
            Toast.makeText(this, "Не вдалося відкрити файл", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Зараховує +1 до статистики, якщо трек слухали достатньо довго.
     * @param force — true при onCompletion (вважаємо за повне прослуховування)
     */
    private void countListenIfNeeded(Song song, boolean force) {
        if (statsCounted) return;
        long total = accumulatedMs;
        if (listenStartMs > 0) {
            total += System.currentTimeMillis() - listenStartMs;
        }
        if (force || total >= MIN_LISTEN_MS) {
            statsManager.increment(song);
            statsCounted = true;
        }
    }

    private void togglePlayPause() {
        if (mediaPlayer == null) return;
        Song current = songList.get(currentIndex);
        if (mediaPlayer.isPlaying()) {
            // Пауза — накопичуємо час
            if (listenStartMs > 0) {
                accumulatedMs += System.currentTimeMillis() - listenStartMs;
                listenStartMs = 0;
            }
            // Перевіряємо, чи вже набрали мінімум
            countListenIfNeeded(current, false);

            mediaPlayer.pause();
            binding.btnPlayPause.setImageResource(R.drawable.ic_play);
            handler.removeCallbacks(updateSeekBar);
            if (visualizer != null) visualizer.setEnabled(false);
        } else {
            listenStartMs = System.currentTimeMillis(); // продовжуємо відлік
            mediaPlayer.start();
            binding.btnPlayPause.setImageResource(R.drawable.ic_pause);
            handler.post(updateSeekBar);
            if (visualizer != null) visualizer.setEnabled(true);
        }
    }

    private String formatTime(int millis) {
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis);
        long seconds = TimeUnit.MILLISECONDS.toSeconds(millis) -
                TimeUnit.MINUTES.toSeconds(minutes);
        return String.format("%d:%02d", minutes, seconds);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updateSeekBar);
    }

    @Override
    protected void onStop() {
        super.onStop();
        releaseVisualizer();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mediaPlayer != null) setupVisualizer();
    }

    private void releaseAll() {
        handler.removeCallbacks(updateSeekBar);
        releaseVisualizer();
        if (mediaPlayer != null) {
            mediaPlayer.stop();
            mediaPlayer.release();
            mediaPlayer = null;
        }
        listenStartMs = 0;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);

        List<Song> newList = intent.getParcelableArrayListExtra("SONG_LIST");
        int newIndex = intent.getIntExtra("SONG_INDEX", -1);

        if (newList != null && !newList.isEmpty() && newIndex >= 0) {
            songList = newList;
            currentIndex = newIndex;
            loadSong(currentIndex);
        }
    }
}