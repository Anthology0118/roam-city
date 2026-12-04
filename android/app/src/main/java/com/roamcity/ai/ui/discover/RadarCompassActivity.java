package com.roamcity.ai.ui.discover;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;

import com.roamcity.ai.algo.GearRecommender;
import com.roamcity.ai.algo.RoutePlanner2Opt;
import com.roamcity.ai.data.RoamRepository;
import com.roamcity.ai.data.model.Spot;
import com.roamcity.ai.databinding.ActivityRadarCompassBinding;
import com.roamcity.ai.ui.map.Map3DActivity;
import com.roamcity.ai.ui.theme.ScenicThemeManager;
import com.roamcity.ai.view.MountainRadarView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class RadarCompassActivity extends AppCompatActivity implements SensorEventListener {
    private static final int REQ_LOCATION = 2001;

    private ActivityRadarCompassBinding binding;
    private RoamRepository repo;
    private SensorManager sensorManager;
    private Sensor rotSensor;
    private Vibrator vibrator;
    private LocationManager locationManager;

    private final String[] anchors = {
            "📍 使用实时 GPS 定位",
            "北京天安门", "上海陆家嘴", "成都春熙路", "西安钟楼", "广州塔", "拉萨布达拉宫"
    };
    private final double[][] anchorCoords = {
            {39.9042, 116.4074}, // GPS placeholder (replaced dynamically by live Location)
            {39.9042, 116.4074}, {31.2304, 121.4737}, {30.6574, 104.0659},
            {34.2594, 108.9470}, {23.1066, 113.3245}, {29.6555, 91.1186}
    };
    private int anchorIdx = 1;
    private boolean usingGps = false;
    private double gpsLat = 39.9042;
    private double gpsLng = 116.4074;
    private float currentHeading = 0f;
    private boolean manualMode = false;
    private String lastLockedId = "";
    private Spot lockedSpot;
    private final List<Spot> radarPool = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRadarCompassBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ScenicThemeManager.getThemeLive(this).observe(this, theme -> {
            if (theme != null) {
                binding.rootRadarCompass.setBackgroundColor(ScenicThemeManager.resolvePageBg(this, theme));
            }
        });

        repo = RoamRepository.getInstance(this);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        }
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

        // Pick top-rated spots sorted for octant de-crowding in updateRadar()
        List<Spot> all = new ArrayList<>(repo.getAllSpots());
        Collections.sort(all, (a, b) -> Double.compare(b.rating, a.rating));
        radarPool.addAll(all);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnSwitchAnchor.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("选择观测坐标基站")
                .setItems(anchors, (d, which) -> {
                    if (which == 0) {
                        requestLiveGpsAnchor();
                    } else {
                        usingGps = false;
                        anchorIdx = which;
                        updateRadar();
                    }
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

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLiveGpsAnchor() {
        if (hasLocationPermission()) {
            fetchLiveLocation();
            return;
        }
        if (ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION)) {
            new AlertDialog.Builder(this)
                    .setTitle("需要位置权限")
                    .setMessage("开启定位权限后，山河方位雷达可根据你当前的真实经纬度计算周边景点的真方位角与直线距离。")
                    .setNegativeButton("暂不开启", null)
                    .setPositiveButton("去授权", (d, w) -> ActivityCompat.requestPermissions(
                            this,
                            new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                            REQ_LOCATION))
                    .show();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQ_LOCATION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (hasLocationPermission()) {
                fetchLiveLocation();
            } else if (!ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION)) {
                new AlertDialog.Builder(this)
                        .setTitle("定位权限被禁用")
                        .setMessage("你已拒绝且不再提示位置权限。若需使用实时 GPS 雷达寻峰，请前往系统设置开启定位权限；当前将继续使用预设城市基站。")
                        .setNegativeButton("继续用城市基站", null)
                        .setPositiveButton("打开系统设置", (d, w) -> {
                            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", getPackageName(), null));
                            startActivity(intent);
                        }).show();
            } else {
                Toast.makeText(this, "未授予位置权限，将继续使用预设城市基站", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @SuppressLint("MissingPermission")
    private void fetchLiveLocation() {
        if (locationManager == null || !hasLocationPermission()) return;
        Location best = null;
        for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    Location loc = locationManager.getLastKnownLocation(provider);
                    if (loc != null && (best == null || loc.getAccuracy() < best.getAccuracy())) {
                        best = loc;
                    }
                }
            } catch (Exception ignored) {}
        }
        if (best != null) {
            applyGpsLocation(best);
        }
        String activeProvider = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                ? LocationManager.GPS_PROVIDER
                : (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null);
        if (activeProvider != null) {
            try {
                locationManager.requestSingleUpdate(activeProvider, new LocationListener() {
                    @Override public void onLocationChanged(@NonNull Location location) {
                        applyGpsLocation(location);
                    }
                    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
                    @Override public void onProviderEnabled(@NonNull String provider) {}
                    @Override public void onProviderDisabled(@NonNull String provider) {}
                }, Looper.getMainLooper());
            } catch (Exception ignored) {}
        } else if (best == null) {
            Toast.makeText(this, "请开启设备定位开关后再试", Toast.LENGTH_SHORT).show();
        }
    }

    private void applyGpsLocation(Location loc) {
        gpsLat = loc.getLatitude();
        gpsLng = loc.getLongitude();
        usingGps = true;
        anchorIdx = 0;
        Toast.makeText(this, String.format(Locale.CHINA, "已锁定实时坐标 (%.4f, %.4f)", gpsLat, gpsLng), Toast.LENGTH_SHORT).show();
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
        double aLat = usingGps ? gpsLat : anchorCoords[anchorIdx][0];
        double aLng = usingGps ? gpsLng : anchorCoords[anchorIdx][1];
        String anchorLabel = usingGps
                ? String.format(Locale.CHINA, "实时GPS (%.2f, %.2f)", gpsLat, gpsLng)
                : anchors[anchorIdx];
        binding.tvHeadingStatus.setText(String.format(Locale.CHINA, "朝向 %d° %s · 基站：%s（转动手机或拖动滑杆）",
                Math.round(currentHeading), compassLabel(currentHeading), anchorLabel));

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
