package com.roamcity.ai.ui.map;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.webkit.WebViewAssetLoader;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.roamcity.ai.R;
import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.ItineraryPlan;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityMap3dBinding;
import com.roamcity.ai.ui.discover.SpotDetailActivity;
import com.roamcity.ai.ui.profile.BookingActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class Map3DActivity extends AppCompatActivity {
    private ActivityMap3dBinding binding;
    private RoamRepository repo;
    private final Gson gson = new Gson();
    private boolean showLabels = true;
    private boolean autoRotate = false;
    private boolean topView = false;
    private boolean flightPlaying = false;
    private boolean mapReady = false;
    private String focusSpotId;
    private final List<Spot> selectedForSolver = new ArrayList<>();
    private ItineraryPlan latestPlan;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMap3dBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBar, (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            lp.topMargin = top + Math.round(8 * getResources().getDisplayMetrics().density);
            v.setLayoutParams(lp);
            return insets;
        });

        repo = RoamRepository.getInstance(this);
        focusSpotId = getIntent().getStringExtra("focus_spot_id");

        // Pre-seed 4 classic spots across China for instant 2-opt demo
        String[] presetIds = {"gugong", "bingmayong", "jiuzhaigou", "xihu"};
        for (String pid : presetIds) {
            Spot sp = repo.getSpotById(pid);
            if (sp != null) selectedForSolver.add(sp);
        }
        binding.tvSelectedSpotsCount.setText("已选 " + selectedForSolver.size() + " 站");

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnClosePopup.setOnClickListener(v -> binding.cardSpotPopup.setVisibility(View.GONE));

        setupControls();
        setupSolver();
        setupWebView();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings ws = binding.webMap3d.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);

        binding.webMap3d.addJavascriptInterface(new JsBridge(), "AndroidBridge");
        binding.webMap3d.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }
        });
        binding.webMap3d.loadUrl("https://appassets.androidplatform.net/assets/map3d/index.html");
    }

    private void setupControls() {
        binding.btnModeElev.setOnClickListener(v -> setTerrainMode("elevation"));
        binding.btnModeClimate.setOnClickListener(v -> setTerrainMode("climate"));
        binding.btnModeHolo.setOnClickListener(v -> setTerrainMode("holo"));

        binding.btnToggleLabels.setOnClickListener(v -> {
            showLabels = !showLabels;
            binding.btnToggleLabels.setText("🏷️ 地名 " + (showLabels ? "开" : "关"));
            evalJs("window.RoamMap && window.RoamMap.setShowLabels(" + showLabels + ")");
        });

        binding.btnToggleRotate.setOnClickListener(v -> {
            autoRotate = !autoRotate;
            binding.btnToggleRotate.setText("🔄 巡航 " + (autoRotate ? "开" : "关"));
            evalJs("window.RoamMap && window.RoamMap.setAutoRotate(" + autoRotate + ")");
        });

        binding.btnResetCam.setOnClickListener(v -> {
            topView = !topView;
            flightPlaying = false;
            binding.btnFlightTour.setText("✈️ 飞行巡演");
            binding.btnResetCam.setText(topView ? "俯视" : "3D视角");
            evalJs("window.RoamMap && window.RoamMap.setCamera('" + (topView ? "top" : "3d") + "')");
        });

        binding.btnFlightTour.setOnClickListener(v -> {
            if (latestPlan == null) {
                binding.btnSolve2Opt.performClick();
            }
            flightPlaying = !flightPlaying;
            binding.btnFlightTour.setText(flightPlaying ? "⏸ 暂停巡演" : "✈️ 飞行巡演");
            binding.flightBar.setVisibility(flightPlaying ? View.VISIBLE : View.GONE);
            evalJs(flightPlaying
                    ? "window.RoamMap && window.RoamMap.startFlightTour()"
                    : "window.RoamMap && window.RoamMap.pauseFlightTour()");
        });

        binding.seekFlight.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    evalJs("window.RoamMap && window.RoamMap.setFlightProgress(" + (progress / 100f) + ")");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        binding.btnTwoOptStudio.setOnClickListener(v -> {
            ArrayList<String> ids = new ArrayList<>();
            for (Spot s : selectedForSolver) ids.add(s.id);
            Intent i = new Intent(this, TwoOptStudioActivity.class);
            i.putExtra("spot_ids", ids);
            startActivity(i);
        });
    }

    private void setTerrainMode(String mode) {
        binding.btnModeElev.setBackgroundResource("elevation".equals(mode) ? R.drawable.bg_btn_primary : R.drawable.bg_glass_pill);
        binding.btnModeClimate.setBackgroundResource("climate".equals(mode) ? R.drawable.bg_btn_primary : R.drawable.bg_glass_pill);
        binding.btnModeHolo.setBackgroundResource("holo".equals(mode) ? R.drawable.bg_btn_primary : R.drawable.bg_glass_pill);
        evalJs("window.RoamMap && window.RoamMap.setMode('" + mode + "')");
    }

    private void setupSolver() {
        BottomSheetBehavior<View> sheet = BottomSheetBehavior.from(binding.bottomSheetSolver);
        sheet.setState(BottomSheetBehavior.STATE_COLLAPSED);

        binding.btnPickSpots.setOnClickListener(v -> {
            List<Spot> all = repo.getAllSpots();
            String[] names = new String[all.size()];
            boolean[] checked = new boolean[all.size()];
            for (int i = 0; i < all.size(); i++) {
                Spot s = all.get(i);
                names[i] = s.name + " (" + s.city + ")";
                for (Spot sel : selectedForSolver) {
                    if (sel.id.equals(s.id)) {
                        checked[i] = true;
                        break;
                    }
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle("选择途径地标（建议 3~8 站）")
                    .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确定", (d, w) -> {
                        selectedForSolver.clear();
                        for (int i = 0; i < all.size(); i++) {
                            if (checked[i]) selectedForSolver.add(all.get(i));
                        }
                        binding.tvSelectedSpotsCount.setText("已选 " + selectedForSolver.size() + " 站");
                    }).show();
        });

        binding.btnSolve2Opt.setOnClickListener(v -> {
            if (selectedForSolver.size() < 2) {
                Toast.makeText(this, "请至少选择 2 个地标生成路线", Toast.LENGTH_SHORT).show();
                return;
            }
            int days = Math.max(2, Math.min(7, (selectedForSolver.size() + 1) / 2));
            latestPlan = RoutePlanner2Opt.buildItinerary(selectedForSolver, days, null, 8.5, selectedForSolver.get(0).id);
            repo.setActiveMapPlan(latestPlan);
            renderSolverPlan(latestPlan);
            pushRouteToJs(latestPlan);
            sheet.setState(BottomSheetBehavior.STATE_EXPANDED);
        });

        binding.btnSaveSolvedTrip.setOnClickListener(v -> {
            if (latestPlan == null) return;
            repo.saveTrip("3D沙盘定制 (" + latestPlan.days_requested + "天)", latestPlan);
            Toast.makeText(this, "已保存到我的行程中心", Toast.LENGTH_SHORT).show();
        });
    }

    private void renderSolverPlan(ItineraryPlan plan) {
        if (plan == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.CHINA, "总里程 %.1fkm（已省路 %.1fkm）· 门票预计 ¥%d\n",
                plan.optimized_distance_km, plan.distance_saved_km, plan.total_ticket_cost));
        for (ItineraryPlan.DayPlan dp : plan.days) {
            sb.append(dp.day).append(": ");
            for (int i = 0; i < dp.stops.size(); i++) {
                ItineraryPlan.PlanStop st = dp.stops.get(i);
                if (i > 0) sb.append(" →(").append(RoutePlanner2Opt.estimateTransit(st.distance_from_prev_km)).append(")→ ");
                sb.append(st.name);
            }
            sb.append("\n");
        }
        binding.tvSolverResult.setText(sb.toString().trim());
        binding.btnSaveSolvedTrip.setVisibility(View.VISIBLE);
    }

    private void pushRouteToJs(ItineraryPlan plan) {
        if (!mapReady || plan == null) return;
        String json = gson.toJson(plan);
        evalJs("window.RoamMap && window.RoamMap.setRoute(" + json + ")");
    }

    private void evalJs(String js) {
        binding.webMap3d.post(() -> binding.webMap3d.evaluateJavascript(js, null));
    }

    public class JsBridge {
        @JavascriptInterface
        public void onMapReady() {
            mapReady = true;
            String spotsJson = gson.toJson(repo.getAllSpots());
            runOnUiThread(() -> {
                evalJs("window.RoamMap && window.RoamMap.setSpots(" + spotsJson + ")");
                ItineraryPlan active = repo.getActiveMapPlanLive().getValue();
                if (active != null && active.days != null && !active.days.isEmpty()) {
                    latestPlan = active;
                    renderSolverPlan(active);
                    pushRouteToJs(active);
                }
                if (focusSpotId != null && !focusSpotId.isEmpty()) {
                    evalJs("window.RoamMap && window.RoamMap.focusSpot('" + focusSpotId + "')");
                }
            });
        }

        @JavascriptInterface
        public void onSpotSelected(String jsonStr) {
            runOnUiThread(() -> {
                try {
                    JsonObject obj = JsonParser.parseString(jsonStr).getAsJsonObject();
                    String id = obj.has("id") ? obj.get("id").getAsString() : "";
                    String name = obj.has("name") ? obj.get("name").getAsString() : "";
                    String city = obj.has("city") ? obj.get("city").getAsString() : "";
                    int price = obj.has("price") ? obj.get("price").getAsInt() : 0;
                    int elev = obj.has("elev") ? obj.get("elev").getAsInt() : 0;
                    String climate = obj.has("climate") ? obj.get("climate").getAsString() : "";

                    binding.cardSpotPopup.setVisibility(View.VISIBLE);
                    binding.tvPopupName.setText(name + " · " + city);
                    binding.tvPopupMeta.setText("海拔约 " + elev + "m · " + climate + " · 门票 " + (price == 0 ? "免费" : "¥" + price));

                    binding.btnPopupDetail.setOnClickListener(v -> {
                        Intent i = new Intent(Map3DActivity.this, SpotDetailActivity.class);
                        i.putExtra("spot_id", id);
                        startActivity(i);
                    });
                    binding.btnPopupBook.setOnClickListener(v -> {
                        Intent i = new Intent(Map3DActivity.this, BookingActivity.class);
                        i.putExtra("spot_id", id);
                        startActivity(i);
                    });
                    binding.btnPopupAddStop.setOnClickListener(v -> {
                        Spot sp = repo.getSpotById(id);
                        if (sp != null) {
                            boolean exists = false;
                            for (Spot s : selectedForSolver) if (s.id.equals(id)) exists = true;
                            if (!exists) selectedForSolver.add(sp);
                            binding.tvSelectedSpotsCount.setText("已选 " + selectedForSolver.size() + " 站");
                            Toast.makeText(Map3DActivity.this, "已加入待规划路线", Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void onFlightStep(String jsonStr) {
            runOnUiThread(() -> {
                try {
                    JsonObject obj = JsonParser.parseString(jsonStr).getAsJsonObject();
                    String from = obj.has("fromName") ? obj.get("fromName").getAsString() : "";
                    String to = obj.has("toName") ? obj.get("toName").getAsString() : "";
                    int elev = obj.has("elevMeters") ? obj.get("elevMeters").getAsInt() : 0;
                    String climate = obj.has("climate") ? obj.get("climate").getAsString() : "";
                    double prog = obj.has("progress") ? obj.get("progress").getAsDouble() : 0;
                    String amsTip = elev >= 2600 ? " · ⚠️高反预警" : "";
                    binding.tvFlightTelemetry.setText(String.format(Locale.CHINA,
                            "✈️ %s ➔ %s · 海拔 %dm (%s)%s", from, to, elev, climate, amsTip));
                    binding.seekFlight.setProgress((int) Math.round(prog * 100));
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public void onProvinceHover(String jsonStr) {
            runOnUiThread(() -> {
                try {
                    JsonObject obj = JsonParser.parseString(jsonStr).getAsJsonObject();
                    String name = obj.has("name") ? obj.get("name").getAsString() : "";
                    int elev = obj.has("meanElev") ? obj.get("meanElev").getAsInt() : 0;
                    String climate = obj.has("climate") ? obj.get("climate").getAsString() : "";
                    binding.tvMapHud.setText(name + " · 平均海拔 " + elev + "m · " + climate);
                } catch (Exception ignored) {}
            });
        }
    }
}
