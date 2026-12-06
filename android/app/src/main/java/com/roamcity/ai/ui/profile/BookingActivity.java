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
import com.roamcity.ai.net.ApiClient;
import com.roamcity.ai.security.CryptoVault;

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

        String defaultName = repo.getPrefs().getString("booking_visitor_name",
                repo.getPrefs().getString("user_name", ""));
        String defaultPhone = repo.getPrefs().getString("booking_visitor_phone",
                repo.getPrefs().getString("user_phone", ""));
        String savedEncId = repo.getPrefs().getString("booking_visitor_id_enc", "");
        String defaultIdCard = savedEncId.isEmpty() ? "" : CryptoVault.decrypt(this, savedEncId);

        binding.etName.setText(defaultName);
        binding.etPhone.setText(defaultPhone);
        binding.etIdCard.setText(defaultIdCard);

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
        if (name.length() < 2) {
            Toast.makeText(this, "请输入真实姓名（至少 2 个字）", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!phone.matches("^1[3-9]\\d{9}$")) {
            Toast.makeText(this, "请输入有效的 11 位大陆手机号", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!idCard.matches("^\\d{17}[\\dXx]$")) {
            Toast.makeText(this, "请输入 18 位有效身份证号", Toast.LENGTH_SHORT).show();
            return;
        }
        String slot = binding.chipAfternoon.isChecked() ? "下午场 12:00-17:00" : "上午场 08:00-12:00";
        String type = binding.chipStudent.isChecked() ? "学生票" : "成人票";

        binding.btnSubmitBook.setEnabled(false);
        binding.btnSubmitBook.setText("正在提交预约...");
        ApiClient.createBookingOnlineOrOffline(
                this, selectedSpot, selectedDate, slot, type, count, name, phone, idCard, email,
                new ApiClient.BookingCallback() {
                    @Override
                    public void onBooked(TicketOrder order, String notice) {
                        repo.getPrefs().edit()
                                .putString("booking_visitor_name", name)
                                .putString("booking_visitor_phone", phone)
                                .putString("booking_visitor_id_enc", CryptoVault.encrypt(BookingActivity.this, idCard))
                                .apply();
                        Toast.makeText(BookingActivity.this, notice, Toast.LENGTH_LONG).show();
                        Intent i = new Intent(BookingActivity.this, TicketOrdersActivity.class);
                        i.putExtra("open_voucher_id", order.id);
                        startActivity(i);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        binding.btnSubmitBook.setEnabled(true);
                        binding.btnSubmitBook.setText("提交预约并出票");
                        Toast.makeText(BookingActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }
}
