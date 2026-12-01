package com.roamcity.ai.utils;

import android.content.Context;
import android.net.Uri;
import android.widget.ImageView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.roamcity.ai.R;

public class ImageLoader {
    public static void load(Context ctx, String uriOrAsset, ImageView iv) {
        if (iv == null || ctx == null) return;
        Object model = uriOrAsset;
        if (uriOrAsset != null && uriOrAsset.startsWith("content://")) {
            model = Uri.parse(uriOrAsset);
        }
        Glide.with(ctx)
                .load(model)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .placeholder(R.color.bg_surface_alt)
                .error(R.color.bg_surface_alt)
                .centerCrop()
                .into(iv);
    }
}
