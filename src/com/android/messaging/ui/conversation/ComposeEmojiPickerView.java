/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.messaging.ui.conversation;

import android.content.Context;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.messaging.R;

/**
 * Compact Material 3 inline emoji picker panel for ComposeMessageView.
 */
public class ComposeEmojiPickerView extends LinearLayout {
    public interface OnEmojiListener {
        void onEmojiSelected(String emoji);
        void onBackspaceClicked();
    }

    private static final int GRID_COLUMNS = 8;

    private static final String[] CATEGORY_ICONS = {
        "\uD83D\uDE00", // Smileys
        "\uD83D\uDC4B", // Gestures & People
        "\u2764\uFE0F", // Hearts & Symbols
        "\uD83C\uDF89", // Food & Celebration
        "\uD83D\uDE80", // Travel & Objects
    };

    private static final String[][] CATEGORY_EMOJIS = {
        {
            "\uD83D\uDE00", "\uD83D\uDE03", "\uD83D\uDE04", "\uD83D\uDE01",
            "\uD83D\uDE06", "\uD83D\uDE05", "\uD83D\uDE02", "\uD83E\uDD23",
            "\uD83D\uDE0A", "\uD83D\uDE07", "\uD83D\uDE42", "\uD83D\uDE43",
            "\uD83D\uDE09", "\uD83D\uDE0C", "\uD83D\uDE0D", "\uD83E\uDD70",
            "\uD83D\uDE18", "\uD83D\uDE17", "\uD83D\uDE19", "\uD83D\uDE1A",
            "\uD83D\uDE0B", "\uD83D\uDE1B", "\uD83D\uDE1D", "\uD83D\uDE1C",
            "\uD83E\uDD2A", "\uD83E\uDD28", "\uD83E\uDDD0", "\uD83E\uDD13",
            "\uD83D\uDE0E", "\uD83E\uDD29", "\uD83E\uDD73", "\uD83D\uDE0F",
            "\uD83D\uDE12", "\uD83D\uDE1E", "\uD83D\uDE14", "\uD83D\uDE1F",
            "\uD83D\uDE15", "\uD83D\uDE41", "\u2639\uFE0F", "\uD83D\uDE23",
            "\uD83D\uDE16", "\uD83D\uDE2B", "\uD83D\uDE29", "\uD83E\uDD7A",
            "\uD83D\uDE22", "\uD83D\uDE2D", "\uD83D\uDE24", "\uD83D\uDE20",
            "\uD83D\uDE21", "\uD83E\uDD2F", "\uD83D\uDE33", "\uD83E\uDD75",
            "\uD83E\uDD76", "\uD83D\uDE31", "\uD83D\uDE28", "\uD83D\uDE30",
            "\uD83E\uDD17", "\uD83E\uDD14", "\uD83E\uDD2D", "\uD83E\uDD2B",
            "\uD83E\uDD25", "\uD83D\uDE36", "\uD83D\uDE10", "\uD83D\uDE11",
            "\uD83D\uDE44", "\uD83D\uDE2C", "\uD83D\uDE2E", "\uD83D\uDE32",
            "\uD83D\uDE34", "\uD83E\uDD24", "\uD83D\uDE37", "\uD83E\uDD12",
        },
        {
            "\uD83D\uDC4B", "\uD83E\uDD1A", "\u270B", "\uD83D\uDD96",
            "\uD83D\uDC4C", "\uD83E\uDD0C", "\u270C\uFE0F", "\uD83E\uDD1E",
            "\uD83E\uDD1F", "\uD83E\uDD18", "\uD83E\uDD19", "\uD83D\uDC48",
            "\uD83D\uDC49", "\uD83D\uDC46", "\uD83D\uDC47", "\u261D\uFE0F",
            "\uD83D\uDC4D", "\uD83D\uDC4E", "\u270A", "\uD83D\uDC4A",
            "\uD83E\uDD1B", "\uD83E\uDD1C", "\uD83D\uDC4F", "\uD83D\uDE4C",
            "\uD83D\uDC50", "\uD83E\uDD32", "\uD83E\uDD1D", "\uD83D\uDE4F",
            "\uD83D\uDCAA", "\uD83E\uDDE0", "\uD83D\uDC40", "\uD83D\uDC8B",
        },
        {
            "\u2764\uFE0F", "\uD83E\uDDE1", "\uD83D\uDC9B", "\uD83D\uDC9A",
            "\uD83D\uDC99", "\uD83D\uDC9C", "\uD83D\uDDA4", "\uD83E\uDD0D",
            "\uD83E\uDD0E", "\uD83D\uDC94", "\u2763\uFE0F", "\uD83D\uDC95",
            "\uD83D\uDC9E", "\uD83D\uDC93", "\uD83D\uDC97", "\uD83D\uDC96",
            "\uD83D\uDC98", "\uD83D\uDC9D", "\u2728", "\uD83D\uDD25",
            "\uD83D\uDCA5", "\uD83D\uDCAF", "\u2B50", "\uD83C\uDF1F",
            "\u2705", "\u274C", "\u2757", "\u2753",
            "\uD83C\uDFB5", "\uD83C\uDFB6", "\uD83D\uDCAC", "\uD83D\uDCAD",
        },
        {
            "\uD83C\uDF89", "\uD83C\uDF8A", "\uD83C\uDF88", "\uD83C\uDF82",
            "\uD83C\uDF81", "\uD83C\uDFC6", "\uD83E\uDD47", "\u2615",
            "\uD83C\uDF75", "\uD83C\uDF7A", "\uD83C\uDF7B", "\uD83C\uDF77",
            "\uD83C\uDF55", "\uD83C\uDF54", "\uD83C\uDF5F", "\uD83C\uDF2E",
            "\uD83C\uDF5C", "\uD83C\uDF63", "\uD83C\uDF69", "\uD83C\uDF6A",
            "\uD83C\uDF6B", "\uD83C\uDF6D", "\uD83C\uDF68", "\uD83C\uDF4E",
            "\uD83C\uDF53", "\uD83C\uDF4C", "\uD83C\uDF49", "\uD83E\uDD51",
        },
        {
            "\uD83D\uDE80", "\u2708\uFE0F", "\uD83D\uDE97", "\uD83D\uDEB2",
            "\uD83C\uDFE0", "\uD83C\uDFD6\uFE0F", "\uD83C\uDF08", "\u2600\uFE0F",
            "\uD83C\uDF19", "\u26A1", "\u2744\uFE0F", "\uD83C\uDF38",
            "\uD83C\uDF39", "\uD83C\uDF3B", "\uD83C\uDF35", "\uD83D\uDC36",
            "\uD83D\uDC31", "\uD83E\uDD8B", "\uD83D\uDCF1", "\uD83D\uDCBB",
            "\uD83D\uDCF7", "\uD83C\uDFA7", "\uD83C\uDFAE", "\u26BD",
            "\uD83C\uDFC0", "\uD83D\uDCC5", "\uD83D\uDCCC", "\u23F0",
        },
    };

    private LinearLayout mCategoryStrip;
    private EmojiGridAdapter mAdapter;
    private OnEmojiListener mListener;
    private int mSelectedCategoryIndex = 0;

    public ComposeEmojiPickerView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mCategoryStrip = findViewById(R.id.emoji_category_strip);
        final ImageButton backspaceButton = findViewById(R.id.emoji_backspace_button);
        backspaceButton.setOnClickListener(v -> {
            if (mListener != null) {
                mListener.onBackspaceClicked();
            }
        });

        final RecyclerView grid = findViewById(R.id.emoji_grid);
        grid.setLayoutManager(new GridLayoutManager(getContext(), GRID_COLUMNS));
        mAdapter = new EmojiGridAdapter();
        grid.setAdapter(mAdapter);

        setupCategoryTabs();
        selectCategory(0);
    }

    public void setOnEmojiListener(final OnEmojiListener listener) {
        mListener = listener;
    }

    private void setupCategoryTabs() {
        mCategoryStrip.removeAllViews();
        final int tabWidth = dpToPx(42);
        final int tabHeight = dpToPx(32);
        final int marginEnd = dpToPx(4);
        for (int i = 0; i < CATEGORY_ICONS.length; i++) {
            final int index = i;
            final TextView tab = new TextView(getContext());
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tabWidth, tabHeight);
            lp.setMarginEnd(marginEnd);
            tab.setLayoutParams(lp);
            tab.setGravity(Gravity.CENTER);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            tab.setText(CATEGORY_ICONS[i]);
            tab.setBackgroundResource(R.drawable.bg_emoji_tab_selected);
            tab.setOnClickListener(v -> selectCategory(index));
            mCategoryStrip.addView(tab);
        }
    }

    private void selectCategory(final int index) {
        mSelectedCategoryIndex = index;
        for (int i = 0; i < mCategoryStrip.getChildCount(); i++) {
            mCategoryStrip.getChildAt(i).setSelected(i == index);
        }
        mAdapter.setEmojis(CATEGORY_EMOJIS[index]);
    }

    private int dpToPx(final int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }

    private class EmojiGridAdapter extends RecyclerView.Adapter<EmojiGridAdapter.EmojiViewHolder> {
        private String[] mEmojis = new String[0];

        void setEmojis(final String[] emojis) {
            mEmojis = emojis;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public EmojiViewHolder onCreateViewHolder(@NonNull final ViewGroup parent,
                final int viewType) {
            final TextView cell = new TextView(parent.getContext());
            cell.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dpToPx(42)));
            cell.setGravity(Gravity.CENTER);
            cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
            final TypedValue outValue = new TypedValue();
            if (parent.getContext().getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
                cell.setBackgroundResource(outValue.resourceId);
            }
            return new EmojiViewHolder(cell);
        }

        @Override
        public void onBindViewHolder(@NonNull final EmojiViewHolder holder, final int position) {
            final String emoji = mEmojis[position];
            holder.mTextView.setText(emoji);
            holder.mTextView.setOnClickListener(v -> {
                if (mListener != null) {
                    mListener.onEmojiSelected(emoji);
                }
            });
        }

        @Override
        public int getItemCount() {
            return mEmojis.length;
        }

        class EmojiViewHolder extends RecyclerView.ViewHolder {
            final TextView mTextView;

            EmojiViewHolder(final TextView textView) {
                super(textView);
                mTextView = textView;
            }
        }
    }
}
