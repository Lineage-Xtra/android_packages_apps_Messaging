/*
 * Copyright (C) 2015 The Android Open Source Project
 * Copyright (C) 2024-2026 The LineageOS Project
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
package com.android.messaging.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import androidx.core.content.res.ResourcesCompat;

import com.android.messaging.Factory;
import com.android.messaging.R;
import com.android.messaging.util.ImageUtils;
import com.android.messaging.util.UiUtils;

/**
 * A singleton cache that holds tinted drawable resources for displaying messages, such as
 * message bubbles, audio attachments etc.
 */
public class ConversationDrawables {
    private static ConversationDrawables sInstance;

    private Drawable mAudioPlayButtonDrawable;
    private Drawable mAudioPauseButtonDrawable;
    private Drawable mIncomingAudioProgressBackgroundDrawable;
    private Drawable mOutgoingAudioProgressBackgroundDrawable;
    private Drawable mAudioProgressForegroundDrawable;
    private Drawable mFastScrollThumbDrawable;
    private Drawable mFastScrollThumbPressedDrawable;
    private Drawable mFastScrollPreviewDrawableLeft;
    private Drawable mFastScrollPreviewDrawableRight;
    private final Context mContext;
    private int mIncomingBubbleColor;
    private int mOutgoingBubbleColor;
    private int mIncomingErrorBubbleColor;
    private int mIncomingAudioButtonColor;
    private int mOutgoingAudioButtonColor;
    private int mSelectedBubbleColor;
    private int mThemeColor;
    private float mBubbleCornerLarge;
    private float mBubbleCornerSmall;

    public static ConversationDrawables get() {
        if (sInstance == null) {
            sInstance = new ConversationDrawables(Factory.get().getApplicationContext());
        }
        return sInstance;
    }

    private ConversationDrawables(final Context context) {
        mContext = context;
        updateDrawables();
    }

    public int getConversationThemeColor() {
        return mThemeColor;
    }

    public void updateDrawables() {
        final Resources resources = mContext.getResources();
        final Resources.Theme theme = mContext.getTheme();

        mAudioPlayButtonDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.ic_play_light, theme);
        mAudioPauseButtonDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.ic_pause_light, theme);
        mIncomingAudioProgressBackgroundDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.audio_progress_bar_background_incoming, theme);
        mOutgoingAudioProgressBackgroundDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.audio_progress_bar_background_outgoing, theme);
        mAudioProgressForegroundDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.audio_progress_bar_progress, theme);
        mFastScrollThumbDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.fastscroll_thumb, theme);
        mFastScrollThumbPressedDrawable = ResourcesCompat.getDrawable(resources,
                R.drawable.fastscroll_thumb_pressed, theme);
        mFastScrollPreviewDrawableLeft = ResourcesCompat.getDrawable(resources,
                R.drawable.fastscroll_preview_left, theme);
        mFastScrollPreviewDrawableRight = ResourcesCompat.getDrawable(resources,
                R.drawable.fastscroll_preview_right, theme);
        mIncomingBubbleColor = resources.getColor(R.color.message_bubble_color_incoming, theme);
        mOutgoingBubbleColor = resources.getColor(R.color.message_bubble_color_outgoing, theme);
        mIncomingErrorBubbleColor =
                resources.getColor(R.color.message_error_bubble_color_incoming, theme);
        mIncomingAudioButtonColor =
                resources.getColor(R.color.message_audio_button_color_incoming, theme);
        mOutgoingAudioButtonColor =
                resources.getColor(R.color.message_audio_button_color_outgoing, theme);
        mSelectedBubbleColor = resources.getColor(R.color.message_bubble_color_selected, theme);
        mThemeColor = resources.getColor(R.color.primary_color, theme);
        mBubbleCornerLarge = resources.getDimension(R.dimen.message_bubble_corner_large);
        mBubbleCornerSmall = resources.getDimension(R.dimen.message_bubble_corner_small);
    }

    public Drawable getBubbleDrawable(final boolean selected, final boolean incoming,
                                      final boolean isError, final String identifier) {
        return getBubbleDrawable(selected, incoming, isError, false, false);
    }

    public Drawable getBubbleDrawable(final boolean selected, final boolean incoming,
                                      final boolean isError, final boolean clusterWithPrev,
                                      final boolean clusterWithNext) {
        final int color;
        if (selected) {
            color = mSelectedBubbleColor;
        } else if (incoming) {
            color = isError ? mIncomingErrorBubbleColor : mIncomingBubbleColor;
        } else {
            color = mOutgoingBubbleColor;
        }

        final float large = mBubbleCornerLarge;
        final float small = mBubbleCornerSmall;
        final boolean isRtl = UiUtils.isRtlMode();
        final boolean alignStart = incoming ^ isRtl;

        final float topLeft;
        final float topRight;
        final float bottomRight;
        final float bottomLeft;
        if (alignStart) {
            topLeft = clusterWithPrev ? small : large;
            topRight = large;
            bottomRight = large;
            bottomLeft = clusterWithNext ? small : large;
        } else {
            topLeft = large;
            topRight = clusterWithPrev ? small : large;
            bottomRight = clusterWithNext ? small : large;
            bottomLeft = large;
        }

        final GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadii(new float[] {
                topLeft, topLeft,
                topRight, topRight,
                bottomRight, bottomRight,
                bottomLeft, bottomLeft
        });
        return drawable;
    }

    private int getAudioButtonColor(final boolean incoming) {
        return incoming ? mIncomingAudioButtonColor : mOutgoingAudioButtonColor;
    }

    public Drawable getPlayButtonDrawable(final boolean incoming) {
        return ImageUtils.getTintedDrawable(
                mContext, mAudioPlayButtonDrawable, getAudioButtonColor(incoming));
    }

    public Drawable getPauseButtonDrawable(final boolean incoming) {
        return ImageUtils.getTintedDrawable(
                mContext, mAudioPauseButtonDrawable, getAudioButtonColor(incoming));
    }

    public Drawable getAudioProgressDrawable(final boolean incoming) {
        return ImageUtils.getTintedDrawable(
                mContext, mAudioProgressForegroundDrawable, getAudioButtonColor(incoming));
    }

    public Drawable getAudioProgressBackgroundDrawable(final boolean incoming) {
        return incoming ? mIncomingAudioProgressBackgroundDrawable :
            mOutgoingAudioProgressBackgroundDrawable;
    }

    public Drawable getFastScrollThumbDrawable(final boolean pressed) {
        if (pressed) {
            return ImageUtils.getTintedDrawable(mContext, mFastScrollThumbPressedDrawable,
                    mThemeColor);
        } else {
            return mFastScrollThumbDrawable;
        }
    }

    public Drawable getFastScrollPreviewDrawable(boolean positionRight) {
        Drawable protoDrawable = positionRight ? mFastScrollPreviewDrawableRight :
            mFastScrollPreviewDrawableLeft;
        return ImageUtils.getTintedDrawable(mContext, protoDrawable, mThemeColor);
    }
}
