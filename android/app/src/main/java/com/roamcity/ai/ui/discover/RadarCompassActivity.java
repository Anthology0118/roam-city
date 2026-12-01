package com.roamcity.ai.ui.discover;

import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.widget.SeekBar;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityRadarCompassBinding;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.view.MountainRadarView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class RadarCompassActivity extends AppCompatActivity implements SensorEventListener {
    private ActivityRadarCompassBinding binding;
    private RoamRepository repo;
    private SensorManager sensorManager;
    private Sensor rotSensor;
    private Vibrator vibrator;

    private final String[] anchors = {"北京天安门", "上海陆家嘴", "成都春熙路", "西安钟楼", "广州塔", "拉萨布达拉宫"};
    private final double[][] anchorCoords = {
            {39.9042, 116.4074}, {31.2304, 121.4737}, {30.6574, 104.0659},
            {34.2594, 108.9470}, {23.1066, 113.3245}, {29.6555, 91.1186}
    };
    private int anchorIdx = 0;
    private float currentHeading = 0f;
    private boolean manualMode = false;
    private String lastLockedId = "";
    private Spot lockedSpot;
    private final List<Spot> radarPool = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityRadarCompassBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repo = RoamRepository.getInstance(this);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);

        // Pick top-rated spots sorted for octant de-crowding in updateRadar()
        List<Spot> all = new ArrayList<>(repo.getAllSpots());
        Collections.sort(all, (a, b) -> Double.compare(b.rating, a.rating));
        radarPool.addAll(all);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnSwitchAnchor.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("切换当前观测站坐标")
                .setItems(anchors, (d, which) -> {
                    anchorIdx = which;
                    updateRadar();
                }).show());

        binding.seekHeading.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    manualMode = true;
                    currentHeading = progress;
                    updateRadar();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        binding.btnOpenTargetDetail.setOnClickListener(v -> {
            if (lockedSpot == null) return;
            Intent i = new Intent(this, SpotDetailActivity.class);
            i.putExtra("spot_id", lockedSpot.id);
            startActivity(i);
        });
        binding.btnOpenTarget3D.setOnClickListener(v -> {
            if (lockedSpot == null) return;
            Intent i = new Intent(this, Map3DActivity.class);
            i.putExtra("focus_spot_id", lockedSpot.id);
            startActivity(i);
        });

        updateRadar();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sensorManager != null && rotSensor != null) {
            sensorManager.registerListener(this, rotSensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (manualMode || event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        float[] rMat = new float[9];
        float[] orient = new float[3];
        SensorManager.getRotationMatrixFromVector(rMat, event.values);
        SensorManager.getOrientation(rMat, orient);
        float deg = (float) Math.toDegrees(orient[0]);
        if (deg < 0) deg += 360f;
        if (Math.abs(deg - currentHeading) >= 1.2f) {
            currentHeading = deg;
            binding.seekHeading.setProgress(Math.round(currentHeading));
            updateRadar();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void updateRadar() {
        double aLat = anchorCoords[anchorIdx][0];
        double aLng = anchorCoords[anchorIdx][1];
        binding.tvHeadingStatus.setText(String.format(Locale.CHINA, "朝向 %d° %s · 基站：%s（转动手机或拖动滑杆）",
                Math.round(currentHeading), compassLabel(currentHeading), anchors[anchorIdx]));

        List<MountainRadarView.RadarBlip> blips = new ArrayList<>();
        Spot bestTarget = null;
        float bestDiff = 999f;
        double bestDist = 0;
        float bestBearing = 0;
        boolean[] octantUsed = new boolean[8];

        for (Spot s : radarPool) {
            double km = RoutePlanner2Opt.haversineKm(aLat, aLng, s.lat, s.lng);
            if (km < 30) continue; // skip anchor itself so blips don't pile in dead center
            float brg = calcBearing(aLat, aLng, s.lat, s.lng);
            int oct = Math.round(brg / 45f) % 8;
            if (octantUsed[oct]) continue;
            octantUsed[oct] = true;

            float diff = Math.abs(shortestAngleDiff(brg, currentHeading));

            MountainRadarView.RadarBlip b = new MountainRadarView.RadarBlip();
            b.id = s.id;
            b.name = s.getShortName();
            b.bearingDeg = brg;
            b.distanceKm = km;
            b.elevationMeters = GearRecommender.estimateElevation(s.lat, s.lng, s.name);
            b.locked = diff <= 15f;
            blips.add(b);

            if (diff < bestDiff) {
                bestDiff = diff;
                bestTarget = s;
                bestDist = km;
                bestBearing = brg;
            }
            if (blips.size() >= 8) break;
        }

        binding.radarView.setHeadingAndBlips(currentHeading, blips);
        if (bestTarget != null) {
            lockedSpot = bestTarget;
            boolean strongLock = bestDiff <= 12f;
            int elev = GearRecommender.estimateElevation(bestTarget.lat, bestTarget.lng, bestTarget.name);
            binding.tvLockedBadge.setText(strongLock ? "🎯 雷达锁定前方山河地标" : "↗ 最接近目标方位（偏差 " + Math.round(bestDiff) + "°）");
            binding.tvLockedName.setText(bestTarget.name + " · " + bestTarget.city);
            binding.tvLockedMetrics.setText(String.format(Locale.CHINA,
                    "真方位 %d° (%s) · 直线 %.0f km · 海拔约 %d m · %s",
                    Math.round(bestBearing), compassLabel(bestBearing), bestDist, elev,
                    bestTarget.price == 0 ? "免费预约" : "门票 ¥" + bestTarget.price));

            if (strongLock && !bestTarget.id.equals(lastLockedId)) {
                lastLockedId = bestTarget.id;
                vibrateTick();
            }
        }
    }

    private void vibrateTick() {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(35);
            }
        } catch (Exception ignored) {}
    }

    private static float calcBearing(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dL = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dL) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dL);
        float brg = (float) Math.toDegrees(Math.atan2(y, x));
        return (brg + 360f) % 360f;
    }

    private static float shortestAngleDiff(float a, float b) {
        float d = (a - b + 540f) % 360f - 180f;
        return d;
    }

    private static String compassLabel(float deg) {
        String[] dirs = {"北", "东北", "东", "东南", "南", "西南", "西", "西北"};
        return dirs[Math.round(deg / 45f) % 8];
    }
}
