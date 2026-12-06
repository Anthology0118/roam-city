package com.roamcity.ai.ui.community;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.NoteComment;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TravelNote;
import com.roamcity.ai.databinding.ActivityNoteDetailBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.utils.ImageLoader;
import com.roamcity.ai.utils.UiDialogs;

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

        boolean isOwnUserNote = note.id != null && note.id.startsWith("un_");
        binding.btnEditNote.setVisibility(isOwnUserNote ? View.VISIBLE : View.GONE);
        binding.btnDeleteNote.setVisibility(isOwnUserNote ? View.VISIBLE : View.GONE);
        binding.btnFollow.setVisibility(isOwnUserNote ? View.GONE : View.VISIBLE);

        binding.btnEditNote.setOnClickListener(v -> showEditNoteDialog());
        binding.btnDeleteNote.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("删除游记")
                .setMessage("确定永久删除游记「" + note.title + "」及其评论吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定删除", (d, w) -> {
                    repo.deleteUserNote(note.id);
                    Toast.makeText(this, "游记已删除", Toast.LENGTH_SHORT).show();
                    finish();
                }).show());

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

    private void showEditNoteDialog() {
        LinearLayout box = UiDialogs.createFormContainer(this);
        EditText etTitle = UiDialogs.addField(this, box, "游记标题", "请输入标题", note.title, InputType.TYPE_CLASS_TEXT);
        EditText etBody = UiDialogs.addField(this, box, "游记正文", "分享旅途见闻与实用攻略...", note.content,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        etBody.setMinLines(4);

        UiDialogs.showValidatedDialog(this, "编辑游记", box, "保存修改", () -> {
            String t = etTitle.getText().toString().trim();
            String b = etBody.getText().toString().trim();
            if (TextUtils.isEmpty(t)) {
                etTitle.setError("标题不能为空");
                etTitle.requestFocus();
                return false;
            }
            if (TextUtils.isEmpty(b)) {
                etBody.setError("正文不能为空");
                etBody.requestFocus();
                return false;
            }
            repo.updateUserNote(note.id, t, b);
            note.title = t;
            note.content = b;
            binding.tvTitle.setText(t);
            binding.tvBody.setText(b);
            Toast.makeText(this, "游记已更新", Toast.LENGTH_SHORT).show();
            return true;
        });
    }

    private void updateLikeBtn() {
        binding.btnLike.setText((note.isLiked ? "❤️ " : "🤍 ") + note.likes);
    }

    private void reloadComments() {
        binding.llComments.removeAllViews();
        List<NoteComment> comments = repo.getComments(note.id);
        String currentUser = repo.getPrefs().getString("user_name", "山河漫游者");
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

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView head = new TextView(this);
            head.setText(c.author + " · " + c.time);
            head.setTextColor(getResources().getColor(R.color.text_tertiary));
            head.setTextSize(12f);
            head.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            topRow.addView(head);

            if (currentUser.equals(c.author)) {
                TextView del = new TextView(this);
                del.setText("删除");
                del.setTextColor(getResources().getColor(R.color.accent_rose));
                del.setTextSize(11.5f);
                del.setPadding(16, 4, 4, 4);
                del.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setTitle("删除评论")
                        .setMessage("确定删除这条评论吗？")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("删除", (d, w) -> {
                            repo.deleteComment(c.id);
                            reloadComments();
                            Toast.makeText(this, "评论已删除", Toast.LENGTH_SHORT).show();
                        }).show());
                topRow.addView(del);
            }

            TextView body = new TextView(this);
            body.setText(c.content);
            body.setTextColor(getResources().getColor(R.color.text_primary));
            body.setTextSize(14f);
            body.setPadding(0, 4, 0, 0);

            row.addView(topRow);
            row.addView(body);
            binding.llComments.addView(row);
        }
    }
}
