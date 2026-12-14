package com.roamcity.ai.ui.common;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Safely wraps a single header View inside an isolated FrameLayout container per ViewHolder,
 * preventing IllegalStateException ("The specified child already has a parent") across layout
 * passes, animations, and adapter resets.
 */
public class SingleHeaderAdapter extends RecyclerView.Adapter<SingleHeaderAdapter.Holder> {
    @Nullable
    private final View headerView;

    public SingleHeaderAdapter(@Nullable View headerView) {
        this.headerView = headerView;
    }

    @Override
    public int getItemCount() {
        return headerView != null ? 1 : 0;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        FrameLayout container = new FrameLayout(parent.getContext());
        container.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return new Holder(container);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        if (headerView == null) return;
        if (headerView.getParent() != holder.container) {
            ViewParent parent = headerView.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(headerView);
            }
            holder.container.removeAllViews();
            holder.container.addView(headerView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }
    }

    public static class Holder extends RecyclerView.ViewHolder {
        final FrameLayout container;

        Holder(@NonNull FrameLayout container) {
            super(container);
            this.container = container;
        }
    }
}
