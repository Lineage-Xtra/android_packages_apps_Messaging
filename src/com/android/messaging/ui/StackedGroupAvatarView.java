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
package com.android.messaging.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.messaging.R;
import com.android.messaging.datamodel.data.ParticipantData;
import com.android.messaging.util.AvatarUriUtil;

import java.util.List;

/**
 * Displays up to 4 overlapping circular participant avatars for a group conversation header,
 * plus an optional "+N" overflow pill (capped at "+99") when there are more than 4 participants.
 */
public class StackedGroupAvatarView extends FrameLayout {
    private static final int MAX_VISIBLE_AVATARS = 4;
    private static final int MAX_OVERFLOW_COUNT = 99;

    private final int mAvatarSizePx;
    private final int mRingPaddingPx;
    private final int mStepXPx;
    private final int mStaggerYPx;
    private final int mBadgeYPx;

    private String mBoundSignature;

    public StackedGroupAvatarView(@NonNull final Context context) {
        this(context, null);
    }

    public StackedGroupAvatarView(@NonNull final Context context,
            @Nullable final AttributeSet attrs) {
        super(context, attrs);
        mAvatarSizePx = dpToPx(30);
        mRingPaddingPx = dpToPx(1.5f);
        mStepXPx = dpToPx(19);
        mStaggerYPx = dpToPx(5);
        mBadgeYPx = dpToPx(2);
    }

    public void setParticipants(@Nullable final List<ParticipantData> participants) {
        if (participants == null || participants.isEmpty()) {
            if (mBoundSignature != null) {
                removeAllViews();
                mBoundSignature = null;
            }
            return;
        }

        final int totalCount = participants.size();
        final int visibleCount = Math.min(totalCount, MAX_VISIBLE_AVATARS);
        final StringBuilder signature = new StringBuilder().append(totalCount);
        for (int i = 0; i < visibleCount; i++) {
            final ParticipantData p = participants.get(i);
            signature.append('|').append(p.getId())
                    .append(':').append(p.getProfilePhotoUri())
                    .append(':').append(p.getFullName());
        }
        final String newSignature = signature.toString();
        if (newSignature.equals(mBoundSignature)) {
            return;
        }
        mBoundSignature = newSignature;

        removeAllViews();

        final Context context = getContext();
        for (int i = 0; i < visibleCount; i++) {
            final ParticipantData participant = participants.get(i);
            final FrameLayout ringContainer = new FrameLayout(context);
            ringContainer.setBackgroundResource(R.drawable.bg_group_avatar_ring);
            ringContainer.setPadding(mRingPaddingPx, mRingPaddingPx, mRingPaddingPx, mRingPaddingPx);

            final ContactIconView avatarView = new ContactIconView(context, null);
            avatarView.setImageClickHandlerDisabled(true);
            final Uri avatarUri = AvatarUriUtil.createAvatarUri(participant);
            avatarView.setImageResourceUri(avatarUri, participant.getContactId(),
                    participant.getLookupKey(), participant.getNormalizedDestination());
            ringContainer.addView(avatarView, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            final LayoutParams lp = new LayoutParams(mAvatarSizePx, mAvatarSizePx);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.setMarginStart(i * mStepXPx);
            lp.topMargin = (i % 2 == 1) ? mStaggerYPx : 0;
            addView(ringContainer, lp);
        }

        if (totalCount > MAX_VISIBLE_AVATARS) {
            final int extraCount = Math.min(totalCount - MAX_VISIBLE_AVATARS, MAX_OVERFLOW_COUNT);
            final FrameLayout badgeRing = new FrameLayout(context);
            badgeRing.setBackgroundResource(R.drawable.bg_group_avatar_ring);
            badgeRing.setPadding(mRingPaddingPx, mRingPaddingPx, mRingPaddingPx, mRingPaddingPx);

            final TextView badgeText = new TextView(context);
            badgeText.setBackgroundResource(R.drawable.bg_group_avatar_overflow);
            badgeText.setTextColor(context.getResources().getColor(
                    R.color.on_primary_container, context.getTheme()));
            badgeText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            badgeText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            badgeText.setGravity(Gravity.CENTER);
            badgeText.setIncludeFontPadding(false);
            badgeText.setText("+" + extraCount);
            badgeRing.addView(badgeText, new FrameLayout.LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            final LayoutParams lp = new LayoutParams(mAvatarSizePx, mAvatarSizePx);
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.setMarginStart(visibleCount * mStepXPx);
            lp.topMargin = mBadgeYPx;
            addView(badgeRing, lp);
        }
    }

    private int dpToPx(final float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }
}
