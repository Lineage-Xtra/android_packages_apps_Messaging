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

package com.android.messaging.ui.mediapicker;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.support.v7.mms.pdu.ContentType;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Size;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.messaging.Factory;
import com.android.messaging.R;
import com.android.messaging.datamodel.binding.ImmutableBindingRef;
import com.android.messaging.datamodel.data.DraftMessageData;
import com.android.messaging.datamodel.data.MediaPickerMessagePartData;
import com.android.messaging.datamodel.data.MessagePartData;
import com.android.messaging.util.LogUtil;
import com.android.messaging.util.OsUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Chooser which displays recent device photos and videos in an inline grid and also provides
 * access to the system photo picker via {@link DocumentImagePicker}.
 */
class GalleryMediaChooser extends MediaChooser {
    private static final int GRID_SPAN_COUNT = 3;
    private static final int MAX_RECENT_MEDIA_COUNT = 90;
    private static final int THUMBNAIL_CACHE_MAX_ENTRIES = 72;

    private final DocumentImagePicker mDocumentImagePicker;
    private final ActivityResultLauncher<String[]> mRequestPermissionsLauncher;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService mMediaLoaderExecutor = Executors.newFixedThreadPool(4);
    private final LruCache<Uri, Bitmap> mThumbnailCache = new LruCache<>(THUMBNAIL_CACHE_MAX_ENTRIES);

    private View mEnabledView;
    private View mPartialAccessBar;
    private View mPermissionView;
    private RecyclerView mRecyclerView;
    private GalleryGridAdapter mAdapter;
    private boolean mIsLoadingMedia;

    GalleryMediaChooser(final MediaPicker mediaPicker) {
        super(mediaPicker);
        mDocumentImagePicker = new DocumentImagePicker(mMediaPicker, data -> {
            if (mBindingRef.isBound()) {
                mMediaPicker.dispatchPendingItemAdded(data);
            }
        });
        mRequestPermissionsLauncher = mediaPicker.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    updatePermissionUiAndLoad();
                });
    }

    @Override
    public int getSupportedMediaTypes() {
        return (MediaPicker.MEDIA_TYPE_IMAGE
                | MediaPicker.MEDIA_TYPE_VIDEO
                | MediaPicker.MEDIA_TYPE_AUDIO);
    }

    @Override
    public int getIconResource() {
        return R.drawable.ic_image_light;
    }

    @Override
    public int getIconDescriptionResource() {
        return R.string.mediapicker_galleryChooserDescription;
    }

    @Override
    int getTabTitleResource() {
        return R.string.mediapicker_tab_gallery;
    }

    @Override
    protected View createView(final ViewGroup container) {
        final LayoutInflater inflater = getLayoutInflater();
        final View view = inflater.inflate(
                R.layout.mediapicker_gallery_chooser,
                container /* root */,
                false /* attachToRoot */);

        mEnabledView = view.findViewById(R.id.mediapicker_enabled);
        mPartialAccessBar = view.findViewById(R.id.gallery_partial_access_bar);
        mPermissionView = view.findViewById(R.id.gallery_permission_view);
        mRecyclerView = view.findViewById(R.id.gallery_recycler_view);

        final View manageButton = view.findViewById(R.id.gallery_manage_access_button);
        if (manageButton != null) {
            manageButton.setOnClickListener(v -> requestMediaPermissions());
        }
        final View allowButton = view.findViewById(R.id.gallery_allow_access_button);
        if (allowButton != null) {
            allowButton.setOnClickListener(v -> requestMediaPermissions());
        }
        final View openPickerButton = view.findViewById(R.id.gallery_open_picker_button);
        if (openPickerButton != null) {
            openPickerButton.setOnClickListener(v -> mDocumentImagePicker.launchPicker());
        }

        mAdapter = new GalleryGridAdapter();
        mRecyclerView.setLayoutManager(new GridLayoutManager(getContext(), GRID_SPAN_COUNT));
        mRecyclerView.setHasFixedSize(true);
        mRecyclerView.setAdapter(mAdapter);

        updatePermissionUiAndLoad();
        return view;
    }

    @Override
    protected void setSelected(final boolean selected) {
        super.setSelected(selected);
        if (selected && mEnabledView != null) {
            updatePermissionUiAndLoad();
        }
    }

    @Override
    void onOpenedChanged(final boolean open) {
        super.onOpenedChanged(open);
        if (open && mEnabledView != null) {
            updatePermissionUiAndLoad();
        }
    }

    @Override
    public boolean canSwipeDown() {
        return mRecyclerView != null && mRecyclerView.getVisibility() == View.VISIBLE
                && mRecyclerView.canScrollVertically(-1);
    }

    @Override
    int getActionBarTitleResId() {
        return R.string.mediapicker_gallery_title;
    }

    private boolean hasFullMediaAccess() {
        return OsUtil.hasPermission(Manifest.permission.READ_MEDIA_IMAGES)
                || OsUtil.hasPermission(Manifest.permission.READ_MEDIA_VIDEO);
    }

    private boolean hasPartialMediaAccess() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                && OsUtil.hasPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    }

    private void requestMediaPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mRequestPermissionsLauncher.launch(new String[] {
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            });
        } else {
            mRequestPermissionsLauncher.launch(new String[] {
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO
            });
        }
    }

    private void updatePermissionUiAndLoad() {
        if (mEnabledView == null || mPermissionView == null) {
            return;
        }
        final boolean fullAccess = hasFullMediaAccess();
        final boolean partialAccess = hasPartialMediaAccess();
        if (fullAccess || partialAccess) {
            mEnabledView.setVisibility(View.VISIBLE);
            mPermissionView.setVisibility(View.GONE);
            if (mPartialAccessBar != null) {
                mPartialAccessBar.setVisibility(
                        (!fullAccess && partialAccess) ? View.VISIBLE : View.GONE);
            }
            if (mAdapter != null) {
                mAdapter.notifyDataSetChanged();
            }
            loadRecentMediaAsync();
        } else {
            mEnabledView.setVisibility(View.GONE);
            mPermissionView.setVisibility(View.VISIBLE);
        }
    }

    private void loadRecentMediaAsync() {
        if (mIsLoadingMedia) {
            return;
        }
        mIsLoadingMedia = true;
        final ContentResolver resolver = Factory.get().getApplicationContext().getContentResolver();
        mMediaLoaderExecutor.execute(() -> {
            final List<GalleryMediaItem> items = queryRecentMedia(resolver);
            mMainHandler.post(() -> {
                mIsLoadingMedia = false;
                if (mAdapter != null) {
                    mAdapter.setItems(items);
                }
            });
        });
    }

    private static List<GalleryMediaItem> queryRecentMedia(final ContentResolver resolver) {
        final List<GalleryMediaItem> items = new ArrayList<>();
        final Uri collection = MediaStore.Files.getContentUri("external");
        final String[] projection = new String[] {
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.MEDIA_TYPE,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.MediaColumns.DURATION,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,
        };
        final String selection = MediaStore.Files.FileColumns.MEDIA_TYPE + "=? OR "
                + MediaStore.Files.FileColumns.MEDIA_TYPE + "=?";
        final String[] selectionArgs = new String[] {
                String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE),
                String.valueOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO),
        };
        final Bundle queryArgs = new Bundle();
        queryArgs.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection);
        queryArgs.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs);
        queryArgs.putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS,
                new String[] { MediaStore.Files.FileColumns.DATE_MODIFIED });
        queryArgs.putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
        queryArgs.putInt(ContentResolver.QUERY_ARG_LIMIT, MAX_RECENT_MEDIA_COUNT);

        try (final Cursor cursor = resolver.query(collection, projection, queryArgs, null)) {
            if (cursor == null) {
                return items;
            }
            final int idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID);
            final int mediaTypeCol =
                    cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE);
            final int mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE);
            final int durationCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION);
            final int widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH);
            final int heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT);

            while (cursor.moveToNext()) {
                final long id = cursor.getLong(idCol);
                final int mediaType = cursor.getInt(mediaTypeCol);
                final boolean isVideo =
                        mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
                String mimeType = cursor.getString(mimeCol);
                if (TextUtils.isEmpty(mimeType)) {
                    mimeType = isVideo ? ContentType.VIDEO_MP4 : ContentType.IMAGE_JPEG;
                }
                final Uri contentUri = ContentUris.withAppendedId(
                        isVideo ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                : MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id);
                final long durationMs = durationCol >= 0 ? cursor.getLong(durationCol) : 0L;
                final int width = widthCol >= 0 ? cursor.getInt(widthCol)
                        : MessagePartData.UNSPECIFIED_SIZE;
                final int height = heightCol >= 0 ? cursor.getInt(heightCol)
                        : MessagePartData.UNSPECIFIED_SIZE;
                items.add(new GalleryMediaItem(contentUri, mimeType, isVideo, durationMs,
                        width > 0 ? width : MessagePartData.UNSPECIFIED_SIZE,
                        height > 0 ? height : MessagePartData.UNSPECIFIED_SIZE));
            }
        } catch (final Exception e) {
            LogUtil.w(LogUtil.BUGLE_TAG, "GalleryMediaChooser: failed to query MediaStore", e);
        }
        return items;
    }

    private MessagePartData findDraftAttachmentForUri(final Uri uri) {
        final ImmutableBindingRef<DraftMessageData> draftRef = mMediaPicker.getDraftMessageDataModel();
        if (draftRef == null || !draftRef.isBound()) {
            return null;
        }
        for (final MessagePartData part : draftRef.getData().getReadOnlyAttachments()) {
            if (uri.equals(part.getContentUri())) {
                return part;
            }
        }
        return null;
    }

    private void onMediaTileClicked(final View anchorView, final GalleryMediaItem item,
            final int adapterPosition) {
        final MessagePartData existing = findDraftAttachmentForUri(item.uri);
        if (existing != null) {
            mMediaPicker.dispatchItemUnselected(existing);
        } else {
            final Rect startRect = new Rect();
            anchorView.getGlobalVisibleRect(startRect);
            final MediaPickerMessagePartData part = new MediaPickerMessagePartData(
                    startRect, item.mimeType, item.uri, item.width, item.height);
            mMediaPicker.dispatchItemsSelected(part, false /* dismissMediaPicker */);
        }
        mMainHandler.post(() -> {
            if (mAdapter != null) {
                mAdapter.notifyItemChanged(adapterPosition);
            }
        });
    }

    private static String formatVideoDuration(final long durationMs) {
        final long totalSeconds = Math.max(0L, durationMs / 1000L);
        final long minutes = totalSeconds / 60L;
        final long seconds = totalSeconds % 60L;
        return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds);
    }

    private static final class GalleryMediaItem {
        final Uri uri;
        final String mimeType;
        final boolean isVideo;
        final long durationMs;
        final int width;
        final int height;

        GalleryMediaItem(final Uri uri, final String mimeType, final boolean isVideo,
                final long durationMs, final int width, final int height) {
            this.uri = uri;
            this.mimeType = mimeType;
            this.isVideo = isVideo;
            this.durationMs = durationMs;
            this.width = width;
            this.height = height;
        }
    }

    private final class GalleryGridAdapter extends RecyclerView.Adapter<GalleryTileViewHolder> {
        private static final int TYPE_BROWSE = 0;
        private static final int TYPE_MEDIA = 1;

        private final List<GalleryMediaItem> mItems = new ArrayList<>();

        void setItems(final List<GalleryMediaItem> items) {
            mItems.clear();
            mItems.addAll(items);
            notifyDataSetChanged();
        }

        @Override
        public int getItemCount() {
            return 1 + mItems.size();
        }

        @Override
        public int getItemViewType(final int position) {
            return position == 0 ? TYPE_BROWSE : TYPE_MEDIA;
        }

        @NonNull
        @Override
        public GalleryTileViewHolder onCreateViewHolder(@NonNull final ViewGroup parent,
                final int viewType) {
            final View itemView = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.mediapicker_gallery_item, parent, false);
            final float density = parent.getResources().getDisplayMetrics().density;
            final int availableWidth = parent.getMeasuredWidth() > 0
                    ? parent.getMeasuredWidth() - parent.getPaddingStart() - parent.getPaddingEnd()
                    : parent.getResources().getDisplayMetrics().widthPixels - Math.round(20 * density);
            final int spacingPx = Math.round(8 * density);
            final int cellSize = Math.max(Math.round(72 * density),
                    availableWidth / GRID_SPAN_COUNT - spacingPx);
            final ViewGroup.LayoutParams lp = itemView.getLayoutParams();
            lp.height = cellSize;
            itemView.setLayoutParams(lp);

            final float cornerRadiusPx = 14f * density;
            itemView.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(final View view, final Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerRadiusPx);
                }
            });
            itemView.setClipToOutline(true);
            return new GalleryTileViewHolder(itemView, cellSize);
        }

        @Override
        public void onBindViewHolder(@NonNull final GalleryTileViewHolder holder,
                final int position) {
            if (getItemViewType(position) == TYPE_BROWSE) {
                holder.bindBrowse(() -> mDocumentImagePicker.launchPicker());
            } else {
                final GalleryMediaItem item = mItems.get(position - 1);
                final boolean selected = findDraftAttachmentForUri(item.uri) != null;
                holder.bindMedia(item, selected, () -> onMediaTileClicked(holder.itemView, item,
                        holder.getBindingAdapterPosition()));
            }
        }
    }

    private final class GalleryTileViewHolder extends RecyclerView.ViewHolder {
        private final ImageView mThumbnail;
        private final View mBrowseContent;
        private final View mVideoBadge;
        private final TextView mVideoDuration;
        private final View mSelectionScrim;
        private final View mCheckIcon;
        private final int mThumbSizePx;
        private Uri mBoundUri;

        GalleryTileViewHolder(@NonNull final View itemView, final int thumbSizePx) {
            super(itemView);
            mThumbSizePx = thumbSizePx;
            mThumbnail = itemView.findViewById(R.id.gallery_item_thumbnail);
            mBrowseContent = itemView.findViewById(R.id.gallery_browse_content);
            mVideoBadge = itemView.findViewById(R.id.gallery_video_badge);
            mVideoDuration = itemView.findViewById(R.id.gallery_video_duration);
            mSelectionScrim = itemView.findViewById(R.id.gallery_item_selection_scrim);
            mCheckIcon = itemView.findViewById(R.id.gallery_item_check);
        }

        void bindBrowse(final Runnable onClick) {
            mBoundUri = null;
            mThumbnail.setImageDrawable(null);
            mThumbnail.setVisibility(View.GONE);
            mBrowseContent.setVisibility(View.VISIBLE);
            mVideoBadge.setVisibility(View.GONE);
            mSelectionScrim.setVisibility(View.GONE);
            mCheckIcon.setVisibility(View.GONE);
            itemView.setOnClickListener(v -> onClick.run());
        }

        void bindMedia(final GalleryMediaItem item, final boolean selected,
                final Runnable onClick) {
            mBoundUri = item.uri;
            mBrowseContent.setVisibility(View.GONE);
            mThumbnail.setVisibility(View.VISIBLE);

            if (item.isVideo && item.durationMs > 0) {
                mVideoBadge.setVisibility(View.VISIBLE);
                mVideoDuration.setText(formatVideoDuration(item.durationMs));
            } else {
                mVideoBadge.setVisibility(View.GONE);
            }

            mSelectionScrim.setVisibility(selected ? View.VISIBLE : View.GONE);
            mCheckIcon.setVisibility(selected ? View.VISIBLE : View.GONE);
            itemView.setOnClickListener(v -> onClick.run());

            final Bitmap cached = mThumbnailCache.get(item.uri);
            if (cached != null && !cached.isRecycled()) {
                mThumbnail.setImageBitmap(cached);
                return;
            }
            mThumbnail.setImageDrawable(null);
            final Uri requestedUri = item.uri;
            final ContentResolver resolver =
                    Factory.get().getApplicationContext().getContentResolver();
            mMediaLoaderExecutor.execute(() -> {
                Bitmap loaded = null;
                try {
                    loaded = resolver.loadThumbnail(requestedUri,
                            new Size(mThumbSizePx, mThumbSizePx), null);
                } catch (final Exception ignored) {
                }
                if (loaded != null) {
                    mThumbnailCache.put(requestedUri, loaded);
                    final Bitmap bitmap = loaded;
                    mMainHandler.post(() -> {
                        if (requestedUri.equals(mBoundUri)) {
                            mThumbnail.setImageBitmap(bitmap);
                        }
                    });
                }
            });
        }
    }
}
