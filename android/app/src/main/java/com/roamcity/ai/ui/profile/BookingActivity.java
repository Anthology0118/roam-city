package com.roamcity.ai.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.chip.Chip;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.data.model.TicketOrder;
import com.roamcity.ai.databinding.ActivityBookingBinding;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class BookingActivity extends AppCompatActivity {
    private ActivityBookingBinding binding;
    private RoamRepository repo;
    private Spot selectedSpot;
    private String selectedDate;
    private int count = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBookingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);

        String sid = getIntent().getStringExtra("spot_id");
        selectedSpot = repo.getSpotById(sid != null ? sid : "gugong");
        if (selectedSpot == null && !repo.getAllSpots().isEmpty()) {
            selectedSpot = repo.getAllSpots().get(0);
        }

        binding.btnBack.setOnClickListener(v -> finish());
        binding.cardPickSpot.setOnClickListener(v -> showSpotPicker());

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
        SimpleDateFormat shortFmt = new SimpleDateFormat("MM-dd", Locale.CHINA);
        Calendar cal = Calendar.getInstance();
        for (int i = 1; i <= 5; i++) {
            cal.add(Calendar.DAY_OF_MONTH, 1);
            String fullDate = fmt.format(cal.getTime());
            String label = (i == 1 ? "明天 " : "") + shortFmt.format(cal.getTime());
            Chip chip = new Chip(this);
            chip.setText(label);
            chip.setCheckable(true);
            if (i == 1) {
                chip.setChecked(true);
                selectedDate = fullDate;
            }
            chip.setOnClickListener(v -> selectedDate = fullDate);
            binding.cgDate.addView(chip);
        }

        binding.etName.setText(repo.getPrefs().getString("user_name", "城市漫游者"));
        binding.etPhone.setText(repo.getPrefs().getString("user_phone", "13800138000"));
        binding.etIdCard.setText("110101199908081234");

        binding.btnQtyMinus.setOnClickListener(v -> {
            if (count > 1) { count--; updatePrice(); }
        });
        binding.btnQtyPlus.setOnClickListener(v -> {
            if (count < 10) { count++; updatePrice(); }
        });
        binding.chipAdult.setOnClickListener(v -> updatePrice());
        binding.chipStudent.setOnClickListener(v -> updatePrice());

        binding.btnSubmitBook.setOnClickListener(v -> submit());
        updateSpotUi();
    }

    private void showSpotPicker() {
        List<Spot> spots = repo.getAllSpots();
        String[] labels = new String[spots.size()];
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            labels[i] = s.name + " (" + s.city + " · " + (s.price == 0 ? "免费" : "¥" + s.price) + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("选择预约景区")
                .setItems(labels, (d, which) -> {
                    selectedSpot = spots.get(which);
                    updateSpotUi();
                }).show();
    }

    private void updateSpotUi() {
        if (selectedSpot == null) return;
        binding.tvSpotName.setText(selectedSpot.name);
        binding.tvSpotMeta.setText(selectedSpot.city + " · 基础票价 " + (selectedSpot.price == 0 ? "免费预约" : "¥" + selectedSpot.price));
        updatePrice();
    }

    private void updatePrice() {
        binding.tvCount.setText(String.valueOf(count));
        if (selectedSpot == null) return;
        boolean student = binding.chipStudent.isChecked();
        int unit = student ? Math.round(selectedSpot.price * 0.5f) : selectedSpot.price;
        int total = unit * count;
        binding.tvTotalPrice.setText("实付 ¥" + total);
    }

    private void submit() {
        if (selectedSpot == null) return;
        String name = binding.etName.getText().toString().trim();
        String phone = binding.etPhone.getText().toString().trim();
        String idCard = binding.etIdCard.getText().toString().trim();
        String email = binding.etEmail.getText().toString().trim();
        if (TextUtils.isEmpty(name) || phone.length() < 7 || idCard.length() < 8) {
            Toast.makeText(this, "请完整填写真实姓名、手机号和证件号", Toast.LENGTH_SHORT).show();
            return;
        }
        String slot = binding.chipAfternoon.isChecked() ? "下午场 13:00-17:00" : "上午场 08:30-12:00";
        String type = binding.chipStudent.isChecked() ? "学生票(半价)" : "成人票";
        TicketOrder order = repo.bookTicketOffline(selectedSpot, selectedDate, slot, type, count, name, phone, idCard, email);
        Toast.makeText(this, "出票成功！凭证号 " + order.id, Toast.LENGTH_LONG).show();
        Intent i = new Intent(this, TicketOrdersActivity.class);
        i.putExtra("open_voucher_id", order.id);
        startActivity(i);
        finish();
    }
}
