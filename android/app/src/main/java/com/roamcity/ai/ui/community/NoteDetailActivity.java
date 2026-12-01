package com.roamcity.ai.ui.community;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.NoteComment;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TravelNote;
import com.roamcity.ai.databinding.ActivityNoteDetailBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.utils.ImageLoader;

import java.util.List;

public class NoteDetailActivity extends AppCompatActivity {
    private ActivityNoteDetailBinding binding;
    private RoamRepository repo;
    private TravelNote note;
    private boolean followed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNoteDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        String noteId = getIntent().getStringExtra("note_id");
        for (TravelNote n : repo.getAllNotes()) {
            if (n.id.equals(noteId)) {
                note = n;
                break;
            }
        }
        if (note == null && !repo.getAllNotes().isEmpty()) {
            note = repo.getAllNotes().get(0);
        }
        if (note == null) {
            finish();
            return;
        }

        binding.btnBack.setOnClickListener(v -> finish());
        ImageLoader.load(this, note.getCoverUri(), binding.ivCover);
        binding.tvAuthorName.setText(note.author);
        binding.tvAuthorMeta.setText((note.avatarTag != null ? note.avatarTag : "旅行者") + " · " + note.date);
        binding.tvTitle.setText(note.title);
        binding.tvBody.setText(note.content);

        if (note.tags != null && !note.tags.isEmpty()) {
            binding.tvTags.setText("#" + TextUtils.join("  #", note.tags));
        } else {
            binding.tvTags.setText("#" + note.category + "  #" + note.city);
        }

        binding.btnFollow.setOnClickListener(v -> {
            followed = !followed;
            binding.btnFollow.setText(followed ? "✓ 已关注" : "+ 关注");
            Toast.makeText(this, followed ? "已关注作者 " + note.author : "已取消关注", Toast.LENGTH_SHORT).show();
        });

        Spot linked = note.spotId != null ? repo.getSpotById(note.spotId) : null;
        if (linked != null) {
            binding.tvLinkedSpotTitle.setText("📍 " + linked.name + " · " + linked.city + " (门票 " + (linked.price == 0 ? "免费" : "¥" + linked.price) + ")");
            binding.cardLinkedSpot.setOnClickListener(v -> {
                Intent i = new Intent(this, SpotDetailActivity.class);
                i.putExtra("spot_id", linked.id);
                startActivity(i);
            });
        } else {
            binding.cardLinkedSpot.setVisibility(View.GONE);
        }

        updateLikeBtn();
        binding.btnLike.setOnClickListener(v -> {
            repo.toggleNoteLike(note.id);
            for (TravelNote updated : repo.getAllNotes()) {
                if (updated.id.equals(note.id)) {
                    note = updated;
                    break;
                }
            }
            updateLikeBtn();
        });

        binding.btnSendComment.setOnClickListener(v -> {
            String txt = binding.etComment.getText().toString().trim();
            if (TextUtils.isEmpty(txt)) return;
            repo.addComment(note.id, txt);
            binding.etComment.setText("");
            reloadComments();
            Toast.makeText(this, "评论已发布", Toast.LENGTH_SHORT).show();
        });

        reloadComments();
    }

    private void updateLikeBtn() {
        binding.btnLike.setText((note.isLiked ? "❤️ " : "🤍 ") + note.likes);
    }

    private void reloadComments() {
        binding.llComments.removeAllViews();
        List<NoteComment> comments = repo.getComments(note.id);
        binding.tvCommentHeader.setText("全部评论 (" + comments.size() + ")");
        if (comments.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有评论，快来抢沙发吧～");
            empty.setTextColor(getResources().getColor(R.color.text_tertiary));
            empty.setPadding(0, 12, 0, 12);
            binding.llComments.addView(empty);
            return;
        }
        for (NoteComment c : comments) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, 10, 0, 10);

            TextView head = new TextView(this);
            head.setText(c.author + " · " + c.time);
            head.setTextColor(getResources().getColor(R.color.text_tertiary));
            head.setTextSize(12f);

            TextView body = new TextView(this);
            body.setText(c.content);
            body.setTextColor(getResources().getColor(R.color.text_primary));
            body.setTextSize(14f);
            body.setPadding(0, 4, 0, 0);

            row.addView(head);
            row.addView(body);
            binding.llComments.addView(row);
        }
    }
}
