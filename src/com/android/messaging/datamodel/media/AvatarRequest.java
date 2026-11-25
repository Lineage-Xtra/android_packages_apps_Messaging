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
package com.android.messaging.datamodel.media;

import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.text.TextUtils;

import androidx.core.content.res.ResourcesCompat;
import androidx.exifinterface.media.ExifInterface;

import com.android.messaging.R;
import com.android.messaging.util.Assert;
import com.android.messaging.util.AvatarUriUtil;
import com.android.messaging.util.LogUtil;
import com.android.messaging.util.UriUtil;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public class AvatarRequest extends UriImageRequest<AvatarRequestDescriptor> {
    private static final float SCALING_FACTOR = 1.0f;

    private boolean mGeneratedMonogramShape;

    public AvatarRequest(final Context context,
            final AvatarRequestDescriptor descriptor) {
        super(context, descriptor);
    }

    @Override
    protected InputStream getInputStreamForResource() throws FileNotFoundException {
        if (UriUtil.isLocalResourceUri(mDescriptor.uri)) {
            return super.getInputStreamForResource();
        } else {
            final Uri primaryUri = AvatarUriUtil.getPrimaryUri(mDescriptor.uri);
            Assert.isTrue(UriUtil.isLocalResourceUri(primaryUri));
            return mContext.getContentResolver().openInputStream(primaryUri);
        }
    }

    @Override
    protected boolean shouldCropToCircle(final ImageResource loadedResource) {
        return super.shouldCropToCircle(loadedResource) && !mGeneratedMonogramShape;
    }

    /**
     * We can load multiple types of images for avatars depending on the uri. The uri should be
     * built by {@link com.android.messaging.util.AvatarUriUtil} which will decide on
     * what uri to build based on the available profile photo and name. Here we will check if the
     * image is a local resource (ie profile photo uri), if the resource isn't a local one we will
     * generate a tile with the first letter of the name.
     */
    @Override
    protected ImageResource loadMediaInternal(List<MediaRequest<ImageResource>> chainedTasks)
            throws IOException {
        Assert.isNotMainThread();
        mGeneratedMonogramShape = false;
        String avatarType = AvatarUriUtil.getAvatarType(mDescriptor.uri);
        Bitmap bitmap = null;
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        final boolean isLocalResourceUri = UriUtil.isLocalResourceUri(mDescriptor.uri) ||
                AvatarUriUtil.TYPE_LOCAL_RESOURCE_URI.equals(avatarType);
        if (isLocalResourceUri) {
            try {
                ImageResource imageResource = super.loadMediaInternal(chainedTasks);
                bitmap = imageResource.getBitmap();
                orientation = imageResource.mOrientation;
            } catch (Exception ex) {
                // If we encountered any exceptions trying to load the local avatar resource,
                // fall back to generated avatar.
                LogUtil.w(LogUtil.BUGLE_IMAGE_TAG, "AvatarRequest: failed to load local avatar " +
                        "resource, switching to fallback rendering", ex);
            }
        }

        final int width = mDescriptor.desiredWidth;
        final int height = mDescriptor.desiredHeight;
        // Check to see if we already got the bitmap. If not get a fallback avatar.
        if (bitmap == null) {
            Uri generatedUri = mDescriptor.uri;
            if (isLocalResourceUri) {
                // If we are here, we just failed to load the local resource. Use the fallback Uri
                // if possible.
                generatedUri = AvatarUriUtil.getFallbackUri(mDescriptor.uri);
                if (generatedUri == null) {
                    // No fallback Uri was provided, use the default avatar.
                    generatedUri = AvatarUriUtil.DEFAULT_BACKGROUND_AVATAR;
                }
            }

            mGeneratedMonogramShape = true;
            avatarType = AvatarUriUtil.getAvatarType(generatedUri);
            if (AvatarUriUtil.TYPE_LETTER_TILE_URI.equals(avatarType)) {
                final String name = AvatarUriUtil.getName(generatedUri);
                if (!TextUtils.isEmpty(name)) {
                    bitmap = renderLetterTile(name, width, height);
                } else {
                    bitmap = renderDefaultAvatar(width, height);
                }
            } else {
                bitmap = renderDefaultAvatar(width, height);
            }
        }
        return new DecodedImageResource(getKey(), bitmap, orientation);
    }

    private Bitmap renderDefaultAvatar(final int width, final int height) {
        final String identifier = AvatarUriUtil.getIdentifier(mDescriptor.uri);
        final int[] colors = resolveTileColors(identifier);

        final Bitmap bitmap = getBitmapPool().createOrReuseBitmap(width, height, Color.TRANSPARENT);
        final Canvas canvas = new Canvas(bitmap);
        drawCircleBackground(canvas, width, height, colors[0]);

        final Drawable baseDrawable = ResourcesCompat.getDrawable(
                mContext.getResources(), R.drawable.ic_person_light, mContext.getTheme());
        if (baseDrawable != null) {
            final Drawable tintedPerson = baseDrawable.mutate();
            tintedPerson.setTint(colors[1]);
            final float dstWidth = Math.min(
                    tintedPerson.getIntrinsicWidth() * SCALING_FACTOR, width * 0.62f);
            final float dstHeight = Math.min(
                    tintedPerson.getIntrinsicHeight() * SCALING_FACTOR, height * 0.62f);

            canvas.save();
            canvas.translate((width - dstWidth) * 0.5f, (height - dstHeight) * 0.5f);
            tintedPerson.setBounds(0, 0, Math.round(dstWidth), Math.round(dstHeight));
            tintedPerson.draw(canvas);
            canvas.restore();
        }

        return bitmap;
    }

    private Bitmap renderLetterTile(final String name, final int width, final int height) {
        final String identifier = AvatarUriUtil.getIdentifier(mDescriptor.uri);
        final int[] colors = resolveTileColors(identifier);

        final Bitmap bitmap = getBitmapPool().createOrReuseBitmap(width, height, Color.TRANSPARENT);
        final Canvas canvas = new Canvas(bitmap);
        drawCircleBackground(canvas, width, height, colors[0]);

        final Resources resources = mContext.getResources();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setColor(colors[1]);
        final float letterToTileRatio = resources.getFraction(R.dimen.letter_to_tile_ratio, 1, 1);
        final int minOfWidthAndHeight = Math.min(width, height);
        paint.setTextSize(letterToTileRatio * minOfWidthAndHeight);

        final int firstCodePoint = Character.toUpperCase(name.codePointAt(0));
        final String firstCharString = new String(Character.toChars(firstCodePoint));
        final Rect textBound = new Rect();
        paint.getTextBounds(firstCharString, 0, firstCharString.length(), textBound);

        final float halfWidth = width * 0.5f;
        final float halfHeight = height * 0.5f;
        final float xOffset = halfWidth - textBound.centerX();
        final float yOffset = halfHeight - textBound.centerY();
        canvas.drawText(firstCharString, xOffset, yOffset, paint);

        return bitmap;
    }

    private void drawCircleBackground(final Canvas canvas, final int width, final int height,
            final int fillColor) {
        final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(fillColor);

        final int minDim = Math.min(width, height);
        final float inset = minDim > 12 ? 1f : 0.5f;
        final float cx = width * 0.5f;
        final float cy = height * 0.5f;
        final float radius = Math.max(1f, minDim * 0.5f - inset);
        canvas.drawCircle(cx, cy, radius, shapePaint);
    }

    private int[] resolveTileColors(final String identifier) {
        final Resources res = mContext.getResources();
        final Resources.Theme theme = mContext.getTheme();
        final int defaultBg = res.getColor(R.color.primary_container, theme);
        final int defaultFg = res.getColor(R.color.on_primary_container, theme);

        if (!TextUtils.isEmpty(identifier) && res.getBoolean(R.bool.contact_colors)) {
            final TypedArray bgColors = res.obtainTypedArray(R.array.letter_tile_colors);
            final TypedArray fgColors = res.obtainTypedArray(R.array.letter_tile_font_colors);
            try {
                final int count = Math.min(bgColors.length(), fgColors.length());
                if (count > 0) {
                    final int index = (identifier.hashCode() & 0x7fffffff) % count;
                    return new int[] {
                            bgColors.getColor(index, defaultBg),
                            fgColors.getColor(index, defaultFg)
                    };
                }
            } finally {
                bgColors.recycle();
                fgColors.recycle();
            }
        }
        return new int[] { defaultBg, defaultFg };
    }

    @Override
    public int getCacheId() {
        return BugleMediaCacheManager.AVATAR_IMAGE_CACHE;
    }
}
