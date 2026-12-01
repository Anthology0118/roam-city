package com.roamcity.ai.ui.mall;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.roamcity.ai.R;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.AddressItem;
import com.roamcity.ai.databinding.ActivityAddressBinding;

import java.util.ArrayList;
import java.util.List;

public class AddressActivity extends AppCompatActivity {
    private ActivityAddressBinding binding;
    private RoamRepository repo;
    private final List<AddressItem> list = new ArrayList<>();
    private AddrAdapter adapter;
    private boolean pickMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddressBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = RoamRepository.getInstance(this);
        pickMode = getIntent().getBooleanExtra("pick_mode", false);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnAddAddress.setOnClickListener(v -> showEditorDialog(null));

        adapter = new AddrAdapter();
        binding.rvAddresses.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAddresses.setAdapter(adapter);
        reload();
    }

    private void reload() {
        list.clear();
        list.addAll(repo.getAddresses());
        adapter.notifyDataSetChanged();
    }

    private void showEditorDialog(AddressItem existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 24, 48, 12);

        EditText etName = makeField("收货人姓名", existing != null ? existing.receiver : "");
        EditText etPhone = makeField("手机号", existing != null ? existing.phone : "");
        EditText etRegion = makeField("省市区（如：北京市海淀区）", existing != null ? existing.region : "");
        EditText etDetail = makeField("详细地址（街道/楼栋/门牌）", existing != null ? existing.detail : "");
        EditText etTag = makeField("标签（家/学校/公司）", existing != null && existing.tag != null ? existing.tag : "默认");
        CheckBox cbDef = new CheckBox(this);
        cbDef.setText("设为默认收货地址");
        cbDef.setChecked(existing == null || existing.isDefault);

        box.addView(etName);
        box.addView(etPhone);
        box.addView(etRegion);
        box.addView(etDetail);
        box.addView(etTag);
        box.addView(cbDef);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? "新增收货地址" : "编辑收货地址")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    String region = etRegion.getText().toString().trim();
                    String detail = etDetail.getText().toString().trim();
                    if (TextUtils.isEmpty(name) || TextUtils.isEmpty(phone) || TextUtils.isEmpty(detail)) {
                        Toast.makeText(this, "请完整填写姓名、电话与详细地址", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    AddressItem item = existing != null ? existing : new AddressItem();
                    item.receiver = name;
                    item.phone = phone;
                    item.region = TextUtils.isEmpty(region) ? "北京市朝阳区" : region;
                    item.detail = detail;
                    item.tag = etTag.getText().toString().trim();
                    item.isDefault = cbDef.isChecked();
                    repo.saveAddress(item);
                    reload();
                }).show();
    }

    private EditText makeField(String hint, String val) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(val);
        et.setTextSize(14f);
        return et;
    }

    class AddrAdapter extends RecyclerView.Adapter<AddrAdapter.VH> {
        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_address, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AddressItem item = list.get(position);
            h.tvDefaultBadge.setVisibility(item.isDefault ? View.VISIBLE : View.GONE);
            if (item.tag != null && !item.tag.isEmpty()) {
                h.tvTagBadge.setVisibility(View.VISIBLE);
                h.tvTagBadge.setText(item.tag);
            } else {
                h.tvTagBadge.setVisibility(View.GONE);
            }
            h.tvNamePhone.setText(item.receiver + "  " + item.phone);
            h.tvFullAddress.setText(item.getFullAddress());

            h.btnSetDefault.setVisibility(item.isDefault ? View.GONE : View.VISIBLE);
            h.btnSetDefault.setOnClickListener(v -> {
                item.isDefault = true;
                repo.saveAddress(item);
                reload();
            });
            h.btnEdit.setOnClickListener(v -> showEditorDialog(item));
            h.btnDelete.setOnClickListener(v -> {
                repo.deleteAddress(item.id);
                reload();
            });
            h.itemView.setOnClickListener(v -> {
                if (pickMode) {
                    Intent res = new Intent();
                    res.putExtra("picked_address", item);
                    setResult(RESULT_OK, res);
                    finish();
                }
            });
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvDefaultBadge, tvTagBadge, tvNamePhone, tvFullAddress, btnSetDefault, btnEdit, btnDelete;

            VH(@NonNull View v) {
                super(v);
                tvDefaultBadge = v.findViewById(R.id.tvDefaultBadge);
                tvTagBadge = v.findViewById(R.id.tvTagBadge);
                tvNamePhone = v.findViewById(R.id.tvNamePhone);
                tvFullAddress = v.findViewById(R.id.tvFullAddress);
                btnSetDefault = v.findViewById(R.id.btnSetDefault);
                btnEdit = v.findViewById(R.id.btnEdit);
                btnDelete = v.findViewById(R.id.btnDelete);
            }
        }
    }
}
