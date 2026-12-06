package com.roamcity.ai.ui.community;

import android.content.res.ColorStateList;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.google.android.material.chip.Chip;
import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.TravelNote;
import com.roamcity.ai.databinding.FragmentCommunityBinding;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.utils.ImageLoader;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CommunityFragment extends Fragment {
    private FragmentCommunityBinding binding;
    private RoamRepository repo;
    private final String[] categories = {"全部", "深度攻略", "摄影打卡", "美食探店", "避坑指南"};
    private final List<Chip> categoryChips = new ArrayList<>();
    private String selectedCat = "全部";
    private String keyword = "";
    private final List<TravelNote> visibleNotes = new ArrayList<>();
    private NoteAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentCommunityBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = RoamRepository.getInstance(requireContext());

        categoryChips.clear();
        for (String cat : categories) {
            Chip chip = new Chip(requireContext());
            chip.setText(cat);
            chip.setCheckable(true);
            chip.setChecked("全部".equals(cat));
            chip.setOnClickListener(v -> {
                selectedCat = cat;
                filterNotes();
            });
            categoryChips.add(chip);
            binding.chipGroupCategory.addView(chip);
        }

        binding.etNoteSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                keyword = s.toString().trim().toLowerCase(Locale.ROOT);
                filterNotes();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        adapter = new NoteAdapter();
        binding.rvNotes.setLayoutManager(new StaggeredGridLayoutManager(2, StaggeredGridLayoutManager.VERTICAL));
        binding.rvNotes.setAdapter(adapter);

        binding.cardRagEntry.setOnClickListener(v -> startActivity(new Intent(requireContext(), GuideRagActivity.class)));
        binding.cardGalleryEntry.setOnClickListener(v -> startActivity(new Intent(requireContext(), GalleryActivity.class)));
        binding.fabPublish.setOnClickListener(v -> startActivity(new Intent(requireContext(), PublishNoteActivity.class)));

        ScenicThemeManager.getThemeLive(requireContext()).observe(getViewLifecycleOwner(), theme -> {
            if (theme == null) return;
            binding.getRoot().setBackgroundColor(ScenicThemeManager.resolvePageBg(requireContext(), theme));
            binding.fabPublish.setBackgroundTintList(ColorStateList.valueOf(theme.primary));
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        filterNotes();
    }

    private void filterNotes() {
        List<TravelNote> all = repo.getAllNotes();
        int[] counts = new int[categories.length];
        visibleNotes.clear();
        for (TravelNote n : all) {
            counts[0]++;
            for (int i = 1; i < categories.length; i++) {
                if (categories[i].equals(n.category)) counts[i]++;
            }
            if (!"全部".equals(selectedCat) && !selectedCat.equals(n.category)) continue;
            if (!keyword.isEmpty()) {
                String hay = (n.title + " " + n.city + " " + n.author + " " + n.content + " " + (n.tags != null ? n.tags : "")).toLowerCase(Locale.ROOT);
                if (!hay.contains(keyword)) continue;
            }
            visibleNotes.add(n);
        }
        for (int i = 0; i < categoryChips.size() && i < categories.length; i++) {
            categoryChips.get(i).setText(categories[i] + " (" + counts[i] + ")");
        }
        adapter.notifyDataSetChanged();
        boolean empty = visibleNotes.isEmpty();
        binding.tvEmptyNotes.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvNotes.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    class NoteAdapter extends RecyclerView.Adapter<NoteAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_note_card, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            TravelNote n = visibleNotes.get(position);
            ImageLoader.load(h.itemView.getContext(), n.getCoverUri(), h.ivCover);
            float density = h.itemView.getResources().getDisplayMetrics().density;
            int fixedH = Math.round((position % 2 == 0 ? 188f : 148f) * density);
            ViewGroup.LayoutParams lp = h.ivCover.getLayoutParams();
            lp.height = fixedH;
            h.ivCover.setLayoutParams(lp);

            h.tvCategory.setText(n.category + " · " + n.city);
            h.tvTitle.setText(n.title);
            h.tvAuthor.setText(n.author);
            h.tvLikes.setText((n.isLiked ? "❤️ " : "🤍 ") + n.likes);
            h.itemView.setOnClickListener(v -> {
                Intent i = new Intent(requireContext(), NoteDetailActivity.class);
                i.putExtra("note_id", n.id);
                startActivity(i);
            });
        }

        @Override
        public int getItemCount() {
            return visibleNotes.size();
        }

        class VH extends RecyclerView.ViewHolder {
            ImageView ivCover;
            TextView tvCategory, tvTitle, tvAuthor, tvLikes;

            VH(@NonNull View v) {
                super(v);
                ivCover = v.findViewById(R.id.ivCover);
                tvCategory = v.findViewById(R.id.tvCategory);
                tvTitle = v.findViewById(R.id.tvTitle);
                tvAuthor = v.findViewById(R.id.tvAuthor);
                tvLikes = v.findViewById(R.id.tvLikes);
            }
        }
    }
}
