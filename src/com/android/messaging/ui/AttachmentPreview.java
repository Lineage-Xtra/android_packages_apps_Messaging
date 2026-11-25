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

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Outline;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import com.android.messaging.R;
import com.android.messaging.datamodel.data.DraftMessageData;
import com.android.messaging.datamodel.data.MediaPickerMessagePartData;
import com.android.messaging.datamodel.data.MessagePartData;
import com.android.messaging.datamodel.data.PendingAttachmentData;
import com.android.messaging.ui.MultiAttachmentLayout.OnAttachmentClickListener;
import com.android.messaging.ui.animation.PopupTransitionAnimation;
import com.android.messaging.ui.conversation.ComposeMessageView;
import com.android.messaging.ui.conversation.ConversationFragment;
import com.android.messaging.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal scrollable strip of rounded attachment preview tiles inside the compose pill,
 * each with its own top-right remove button.
 */
public class AttachmentPreview extends FrameLayout implements OnAttachmentClickListener {
    private HorizontalScrollView mScrollView;
    private LinearLayout mAttachmentStrip;
    private ComposeMessageView mComposeMessageView;
    private int mAnimatedHeight = -1;
    private Animator mCloseGapAnimator;
    private final Handler mHandler;
    private Runnable mHideRunnable;
    private boolean mPendingHideCanceled;
    private boolean mSuppressPreview;

    private PopupTransitionAnimation mPopupTransitionAnimation;

    public AttachmentPreview(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        mHandler = new Handler(Looper.getMainLooper());
    }

    public void setSuppressPreview(final boolean suppress) {
        mSuppressPreview = suppress;
        if (suppress) {
            hideImmediately();
        }
    }

    public void hideImmediately() {
        cancelCloseGapAnimation();
        cancelPendingHide();
        if (mHideRunnable != null) {
            mHandler.removeCallbacks(mHideRunnable);
            mHideRunnable = null;
        }
        stopPopupAnimation();
        if (mAttachmentStrip != null) {
            mAttachmentStrip.removeAllViews();
        }
        setVisibility(GONE);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mScrollView = findViewById(R.id.attachment_scroll_view);
        mAttachmentStrip = findViewById(R.id.attachment_strip);
    }

    public void setComposeMessageView(final ComposeMessageView composeMessageView) {
        mComposeMessageView = composeMessageView;
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        if (mAnimatedHeight >= 0) {
            setMeasuredDimension(getMeasuredWidth(), mAnimatedHeight);
        }
    }

    private void cancelPendingHide() {
        mPendingHideCanceled = true;
    }

    public void hideAttachmentPreview() {
        if (getVisibility() != GONE) {
            startCloseGapAnimationOnAttachmentClear();

            if (mAttachmentStrip.getChildCount() > 0) {
                mPendingHideCanceled = false;
                UiUtils.revealOrHideViewWithAnimation(mAttachmentStrip, INVISIBLE, () -> {
                    if (!mPendingHideCanceled) {
                        stopPopupAnimation();
                        mAttachmentStrip.removeAllViews();
                        setVisibility(GONE);
                    }
                });
            } else {
                mAttachmentStrip.removeAllViews();
                setVisibility(GONE);
            }
        }
    }

    public void onAttachmentsChanged(final DraftMessageData draftMessageData) {
        if (mSuppressPreview) {
            hideImmediately();
            return;
        }
        final List<MessagePartData> attachments = draftMessageData.getReadOnlyAttachments();
        final List<PendingAttachmentData> pendingAttachments =
                draftMessageData.getReadOnlyPendingAttachments();

        // Any change in attachments would invalidate the animated height animation.
        cancelCloseGapAnimation();

        final int combinedAttachmentCount = attachments.size() + pendingAttachments.size();
        if (combinedAttachmentCount == 0) {
            mHideRunnable = () -> {
                mHideRunnable = null;
                if (attachments.size() + pendingAttachments.size() == 0) {
                    hideAttachmentPreview();
                }
            };
            if (draftMessageData.isSending()) {
                mHandler.postDelayed(mHideRunnable,
                        ConversationFragment.MESSAGE_ANIMATION_MAX_WAIT);
            } else {
                mHideRunnable.run();
            }
            return;
        }

        cancelPendingHide();
        final boolean wasHidden = getVisibility() != VISIBLE;
        final int previousChildCount = mAttachmentStrip.getChildCount();
        if (wasHidden) {
            setVisibility(VISIBLE);
        }
        mAttachmentStrip.setVisibility(VISIBLE);

        final List<MessagePartData> combinedAttachments = new ArrayList<>(combinedAttachmentCount);
        combinedAttachments.addAll(attachments);
        combinedAttachments.addAll(pendingAttachments);

        mAttachmentStrip.removeAllViews();
        final LayoutInflater layoutInflater = LayoutInflater.from(getContext());
        final int tileSize = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 84, getResources().getDisplayMetrics()));
        final float cornerRadius = getResources().getDimension(
                R.dimen.attachment_rounded_corner_radius);

        View firstAnimatedTile = null;
        for (int i = 0; i < combinedAttachments.size(); i++) {
            final MessagePartData attachment = combinedAttachments.get(i);
            final View tileRoot = layoutInflater.inflate(
                    R.layout.attachment_preview_tile, mAttachmentStrip, false);
            final FrameLayout tileContent = tileRoot.findViewById(R.id.attachment_tile_content);
            final ImageButton removeButton = tileRoot.findViewById(
                    R.id.attachment_tile_close_button);

            final boolean useSquareThumbnail = attachment instanceof PendingAttachmentData
                    || attachment.isImage()
                    || attachment.isVideo();
            final int viewType = useSquareThumbnail
                    ? AttachmentPreviewFactory.TYPE_MULTIPLE
                    : AttachmentPreviewFactory.TYPE_SINGLE;
            final View previewView = AttachmentPreviewFactory.createAttachmentPreview(
                    layoutInflater, attachment, tileContent, viewType,
                    true /* startImageRequest */, this);
            if (previewView != null) {
                if (useSquareThumbnail) {
                    final ViewGroup.LayoutParams contentLp = tileContent.getLayoutParams();
                    contentLp.width = tileSize;
                    contentLp.height = tileSize;
                    tileContent.setLayoutParams(contentLp);

                    previewView.setLayoutParams(new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                    final View pendingImage = previewView.findViewById(R.id.pending_item_view);
                    if (pendingImage != null) {
                        final ViewGroup.LayoutParams pendingLp = pendingImage.getLayoutParams();
                        pendingLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                        pendingLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                        pendingImage.setLayoutParams(pendingLp);
                        pendingImage.setBackgroundColor(getResources().getColor(
                                R.color.surface_container_high, getContext().getTheme()));
                    }
                    tileContent.setOutlineProvider(new ViewOutlineProvider() {
                        @Override
                        public void getOutline(final View view, final Outline outline) {
                            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                                    cornerRadius);
                        }
                    });
                    tileContent.setClipToOutline(true);
                }
                tileContent.addView(previewView);
            }

            removeButton.setOnClickListener(v -> {
                if (mComposeMessageView != null) {
                    mComposeMessageView.removeAttachment(attachment);
                }
            });

            mAttachmentStrip.addView(tileRoot);
            if (i == 0) {
                firstAnimatedTile = tileRoot;
            }
        }

        if (wasHidden && combinedAttachmentCount == 1 && firstAnimatedTile != null) {
            tryAnimateViewIn(combinedAttachments.get(0), firstAnimatedTile);
        }
        if (combinedAttachments.size() > previousChildCount && mScrollView != null) {
            mScrollView.post(() -> mScrollView.fullScroll(View.FOCUS_RIGHT));
        }
    }

    public void onMessageAnimationStart() {
        if (mHideRunnable == null) {
            return;
        }
        mHandler.removeCallbacks(mHideRunnable);
        setVisibility(View.INVISIBLE);
        mHideRunnable.run();
    }

    private void tryAnimateViewIn(final MessagePartData attachmentData, final View view) {
        if (attachmentData instanceof MediaPickerMessagePartData) {
            final Rect startRect = ((MediaPickerMessagePartData) attachmentData).getStartRect();
            stopPopupAnimation();
            mPopupTransitionAnimation = new PopupTransitionAnimation(startRect, view);
            mPopupTransitionAnimation.startAfterLayoutComplete();
        }
    }

    private void stopPopupAnimation() {
        if (mPopupTransitionAnimation != null) {
            mPopupTransitionAnimation.cancel();
            mPopupTransitionAnimation = null;
        }
    }

    public void setAnimatedHeight(final int animatedHeight) {
        if (mAnimatedHeight != animatedHeight) {
            mAnimatedHeight = animatedHeight;
            requestLayout();
        }
    }

    private void startCloseGapAnimationOnAttachmentClear() {
        cancelCloseGapAnimation();
        mCloseGapAnimator = ObjectAnimator.ofInt(this, "animatedHeight", getHeight(), 0);
        mCloseGapAnimator.start();
    }

    private void cancelCloseGapAnimation() {
        if (mCloseGapAnimator != null) {
            mCloseGapAnimator.cancel();
            mCloseGapAnimator = null;
        }
        mAnimatedHeight = -1;
    }

    @Override
    public boolean onAttachmentClick(final MessagePartData attachment,
            final Rect viewBoundsOnScreen, final boolean longPress) {
        if (longPress) {
            mComposeMessageView.onAttachmentPreviewLongClicked();
            return true;
        }

        if (!(attachment instanceof PendingAttachmentData) && attachment.isImage()) {
            mComposeMessageView.displayPhoto(attachment.getContentUri(), viewBoundsOnScreen);
            return true;
        }
        return false;
    }
}
