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

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.widget.ProgressBar;

import androidx.core.graphics.ColorUtils;

import com.android.messaging.R;

/**
 * Material 3 Expressive wavy audio playback progress bar synchronized with audio attachment
 * playback. Animates a smooth squiggly active wave while playing and settles flat when paused.
 */
public class AudioPlaybackProgressBar extends ProgressBar implements PlaybackStateView {
    private static final int PROGRESS_MAX = 1000;
    private static final float AMPLITUDE_TRANSITION_DURATION_MS = 220f;
    private static final int TRACK_INACTIVE_ALPHA = 72;

    private final Paint mActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mInactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mWavePath = new Path();

    private final float mStrokeWidthPx;
    private final float mWaveAmplitudePx;
    private final float mWavelengthPx;
    private final float mWaveSpeedPxPerSec;
    private final float mGapPx;
    private final float mEndTaperPx;
    private final float mStopDotRadiusPx;
    private final float mWaveSampleStepPx;

    private final ValueAnimator mFrameAnimator;

    private long mDurationInMillis;
    private long mCumulativeTime = 0;
    private long mCurrentPlayStartTime = 0;
    private long mLastFrameTimeMs = 0;

    private float mProgressFraction = 0f;
    private float mPhaseOffsetPx = 0f;
    private float mAmplitudeFraction = 0f;
    private boolean mPlaying = false;
    private boolean mIncoming = false;

    public AudioPlaybackProgressBar(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        setMax(PROGRESS_MAX);
        setBackground(null);
        setProgressDrawable(null);

        final float density = getResources().getDisplayMetrics().density;
        mStrokeWidthPx = 2.5f * density;
        mWaveAmplitudePx = 2.6f * density;
        mWavelengthPx = 20f * density;
        mWaveSpeedPxPerSec = 28f * density;
        mGapPx = 4f * density;
        mEndTaperPx = 8f * density;
        mStopDotRadiusPx = 1.6f * density;
        mWaveSampleStepPx = Math.max(1.5f, 1.5f * density);

        mActivePaint.setStyle(Paint.Style.STROKE);
        mActivePaint.setStrokeWidth(mStrokeWidthPx);
        mActivePaint.setStrokeCap(Paint.Cap.ROUND);
        mActivePaint.setStrokeJoin(Paint.Join.ROUND);

        mInactivePaint.setStyle(Paint.Style.STROKE);
        mInactivePaint.setStrokeWidth(mStrokeWidthPx);
        mInactivePaint.setStrokeCap(Paint.Cap.ROUND);

        mFrameAnimator = ValueAnimator.ofFloat(0f, 1f);
        mFrameAnimator.setDuration(1000L);
        mFrameAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mFrameAnimator.addUpdateListener(animator -> onAnimationFrame());

        updateAppearance();
    }

    /**
     * Sets the duration of the audio that's being played, in milliseconds.
     */
    public void setDuration(final long durationInMillis) {
        mDurationInMillis = durationInMillis;
    }

    @Override
    public void restart() {
        reset();
        resume();
    }

    @Override
    public void reset() {
        mPlaying = false;
        mCumulativeTime = 0;
        mCurrentPlayStartTime = 0;
        mProgressFraction = 0f;
        setProgress(0);
        if (mAmplitudeFraction <= 0f) {
            stopAnimator();
        } else {
            startAnimator();
        }
        invalidate();
    }

    @Override
    public void resume() {
        mCurrentPlayStartTime = SystemClock.elapsedRealtime();
        mLastFrameTimeMs = mCurrentPlayStartTime;
        mPlaying = true;
        startAnimator();
    }

    @Override
    public void pause() {
        if (mPlaying) {
            mCumulativeTime += SystemClock.elapsedRealtime() - mCurrentPlayStartTime;
            mPlaying = false;
            mLastFrameTimeMs = SystemClock.elapsedRealtime();
            startAnimator();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimator();
        super.onDetachedFromWindow();
    }

    private void onAnimationFrame() {
        final long now = SystemClock.elapsedRealtime();
        final float dtMs = (mLastFrameTimeMs > 0)
                ? Math.min(100f, Math.max(0f, now - mLastFrameTimeMs))
                : 16f;
        mLastFrameTimeMs = now;

        if (mPlaying) {
            if (mDurationInMillis > 0) {
                final float fraction =
                        (mCumulativeTime + now - mCurrentPlayStartTime) / (float) mDurationInMillis;
                mProgressFraction = Math.max(0f, Math.min(1f, fraction));
                setProgress(Math.round(mProgressFraction * PROGRESS_MAX));
            }
            mPhaseOffsetPx = (mPhaseOffsetPx + mWaveSpeedPxPerSec * (dtMs / 1000f))
                    % mWavelengthPx;
            mAmplitudeFraction = Math.min(1f,
                    mAmplitudeFraction + (dtMs / AMPLITUDE_TRANSITION_DURATION_MS));
        } else {
            mAmplitudeFraction = Math.max(0f,
                    mAmplitudeFraction - (dtMs / AMPLITUDE_TRANSITION_DURATION_MS));
            if (mAmplitudeFraction <= 0f) {
                stopAnimator();
            }
        }
        invalidate();
    }

    private void startAnimator() {
        if (!mFrameAnimator.isStarted()) {
            mLastFrameTimeMs = SystemClock.elapsedRealtime();
            mFrameAnimator.start();
        }
    }

    private void stopAnimator() {
        if (mFrameAnimator.isStarted()) {
            mFrameAnimator.cancel();
        }
        mLastFrameTimeMs = 0;
    }

    @Override
    protected synchronized void onDraw(final Canvas canvas) {
        final int width = getWidth();
        final int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        final float pad = mStrokeWidthPx * 0.5f + 1f;
        final float trackStart = getPaddingStart() + pad;
        final float trackEnd = width - getPaddingEnd() - pad;
        if (trackEnd <= trackStart) {
            return;
        }

        final float centerY = height * 0.5f;
        final float trackLen = trackEnd - trackStart;
        final float clampedProgress = Math.max(0f, Math.min(1f, mProgressFraction));
        final boolean isRtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;

        final float activeLen = trackLen * clampedProgress;
        final float gap = (clampedProgress > 0f && clampedProgress < 1f)
                ? Math.min(mGapPx, Math.max(0f, trackLen - activeLen))
                : 0f;

        final float activeStartX;
        final float activeEndX;
        final float inactiveStartX;
        final float inactiveEndX;
        if (!isRtl) {
            activeStartX = trackStart;
            activeEndX = trackStart + activeLen;
            inactiveStartX = Math.min(trackEnd, activeEndX + gap);
            inactiveEndX = trackEnd;
        } else {
            activeEndX = trackEnd;
            activeStartX = trackEnd - activeLen;
            inactiveStartX = trackStart;
            inactiveEndX = Math.max(trackStart, activeStartX - gap);
        }

        // Draw inactive flat remainder track + subtle MD3E end stop dot.
        if (inactiveEndX - inactiveStartX > 0.5f) {
            canvas.drawLine(inactiveStartX, centerY, inactiveEndX, centerY, mInactivePaint);
            drawStopDot(canvas, isRtl ? trackStart : trackEnd, centerY);
        }

        // Draw active MD3E wave (or straight line when amplitude has settled to 0).
        if (activeEndX - activeStartX > 0.5f) {
            final float amp = mWaveAmplitudePx * mAmplitudeFraction;
            if (amp <= 0.1f) {
                canvas.drawLine(activeStartX, centerY, activeEndX, centerY, mActivePaint);
            } else {
                buildWavePath(activeStartX, activeEndX, centerY, amp, isRtl);
                canvas.drawPath(mWavePath, mActivePaint);
            }
        }
    }

    private void drawStopDot(final Canvas canvas, final float x, final float y) {
        final Paint.Style oldStyle = mActivePaint.getStyle();
        mActivePaint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x, y, mStopDotRadiusPx, mActivePaint);
        mActivePaint.setStyle(oldStyle);
    }

    private void buildWavePath(final float startX, final float endX, final float centerY,
            final float peakAmplitude, final boolean isRtl) {
        mWavePath.rewind();
        final float span = endX - startX;
        final float taperSpan = Math.max(1f, Math.min(mEndTaperPx, span * 0.5f));
        final float twoPiOverWavelength = (float) (2.0 * Math.PI / mWavelengthPx);
        final float phaseSign = isRtl ? 1f : -1f;

        mWavePath.moveTo(startX, centerY);
        for (float x = startX + mWaveSampleStepPx; x < endX; x += mWaveSampleStepPx) {
            final float distFromStart = x - startX;
            final float distFromEnd = endX - x;
            final float edgeTaper = Math.min(1f,
                    Math.min(distFromStart, distFromEnd) / taperSpan);
            final float y = centerY + peakAmplitude * edgeTaper
                    * (float) Math.sin((x + phaseSign * mPhaseOffsetPx) * twoPiOverWavelength);
            mWavePath.lineTo(x, y);
        }
        mWavePath.lineTo(endX, centerY);
    }

    private void updateAppearance() {
        final Resources res = getResources();
        final Resources.Theme theme = getContext().getTheme();
        final int activeColor = res.getColor(
                mIncoming ? R.color.message_text_color_incoming
                        : R.color.message_text_color_outgoing,
                theme);
        mActivePaint.setColor(activeColor);
        mInactivePaint.setColor(ColorUtils.setAlphaComponent(activeColor, TRACK_INACTIVE_ALPHA));
        invalidate();
    }

    public void setVisualStyle(final boolean incoming) {
        if (mIncoming != incoming) {
            mIncoming = incoming;
            updateAppearance();
        }
    }
}
