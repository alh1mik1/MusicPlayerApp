package com.example.musicplayerapp;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class StatsActivity extends AppCompatActivity {

    private List<StatsManager.SongStat> allStats = new ArrayList<>();
    private StatsAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stats);

        ImageButton btnClose = findViewById(R.id.btnStatsClose);
        RecyclerView recycler = findViewById(R.id.recyclerStats);
        EditText searchStats = findViewById(R.id.searchStats);

        btnClose.setOnClickListener(v -> finish());

        StatsManager statsManager = new StatsManager(this);
        allStats = statsManager.getAllSorted();

        adapter = new StatsAdapter(new ArrayList<>(allStats));
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        searchStats.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterStats(s.toString());
            }
        });
    }

    private void filterStats(String query) {
        String q = query.trim().toLowerCase();
        if (q.isEmpty()) {
            adapter.setData(new ArrayList<>(allStats));
            return;
        }
        List<StatsManager.SongStat> filtered = new ArrayList<>();
        for (StatsManager.SongStat stat : allStats) {
            if (stat.title.toLowerCase().contains(q) || stat.artist.toLowerCase().contains(q)) {
                filtered.add(stat);
            }
        }
        adapter.setData(filtered);
    }

    // ─── Адаптер ─────────────────────────────────────────────────────────

    static class StatsAdapter extends RecyclerView.Adapter<StatsAdapter.VH> {
        private List<StatsManager.SongStat> data;

        StatsAdapter(List<StatsManager.SongStat> data) { this.data = data; }

        void setData(List<StatsManager.SongStat> newData) {
            this.data = newData;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_stat, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            StatsManager.SongStat stat = data.get(position);
            holder.rank.setText(String.valueOf(position + 1));
            holder.title.setText(stat.title);
            holder.artist.setText(stat.artist);
            holder.count.setText(stat.playCount + " разів");
        }

        @Override public int getItemCount() { return data.size(); }

        static class VH extends RecyclerView.ViewHolder {
            TextView rank, title, artist, count;
            VH(View v) {
                super(v);
                rank   = v.findViewById(R.id.textStatRank);
                title  = v.findViewById(R.id.textStatTitle);
                artist = v.findViewById(R.id.textStatArtist);
                count  = v.findViewById(R.id.textStatCount);
            }
        }
    }
}
