package com.roamcity.ai.utils;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.roamcity.ai.R;

public class ImageLoader {
    public static void load(Context ctx, String uriOrAsset, ImageView iv) {
        loadInternal(ctx, uriOrAsset, iv, 0, 0, false);
    }

    public static void loadThumb(Context ctx, String uriOrAsset, ImageView iv, int widthPx, int heightPx) {
        loadInternal(ctx, uriOrAsset, iv, widthPx, heightPx, true);
    }

    private static void loadInternal(Context ctx, String uriOrAsset, ImageView iv,
                                     int widthPx, int heightPx, boolean isThumb) {
        if (iv == null || ctx == null) return;
        if (ctx instanceof Activity) {
            Activity act = (Activity) ctx;
            if (act.isFinishing() || act.isDestroyed()) return;
        }
        boolean isLocalAsset = uriOrAsset != null && uriOrAsset.startsWith("file:///android_asset/");
        Object model = uriOrAsset;
        if (uriOrAsset != null && uriOrAsset.startsWith("content://")) {
            model = Uri.parse(uriOrAsset);
        }

        try {
            RequestBuilder<android.graphics.drawable.Drawable> req = Glide.with(ctx)
                    .load(model)
                    .diskCacheStrategy(isLocalAsset ? DiskCacheStrategy.NONE : DiskCacheStrategy.AUTOMATIC)
                    .format(DecodeFormat.PREFER_RGB_565)
                    .placeholder(R.color.bg_surface_alt)
                    .error(R.color.bg_surface_alt)
                    .centerCrop();

            if (widthPx > 0 && heightPx > 0) {
                req = req.override(widthPx, heightPx);
            }
            if (isThumb) {
                req = req.dontAnimate();
            }
            req.into(iv);
        } catch (IllegalArgumentException ignored) {
        }
    }
}