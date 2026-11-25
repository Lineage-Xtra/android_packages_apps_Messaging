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

package com.android.messaging.ui.conversationlist;

import android.content.Context;
import android.database.Cursor;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.android.messaging.R;
import com.android.messaging.datamodel.DatabaseHelper.ConversationColumns;
import com.android.messaging.ui.CursorRecyclerAdapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Provides an interface to expose Conversation List Cursor data to a UI widget like a ListView.
 */
public class ConversationListAdapter
        extends CursorRecyclerAdapter<ConversationListAdapter.ConversationListViewHolder> {

    private final ConversationListItemView.HostInterface mClivHostInterface;
    private String mSearchQuery = "";
    private List<Integer> mFilteredPositions;

    public ConversationListAdapter(final Context context, final Cursor cursor,
            final ConversationListItemView.HostInterface clivHostInterface) {
        super(context, cursor, 0);
        mClivHostInterface = clivHostInterface;
        setHasStableIds(true);
    }

    public void setSearchQuery(final String query) {
        final String normalized = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        if (TextUtils.equals(mSearchQuery, normalized)) {
            return;
        }
        mSearchQuery = normalized;
        rebuildFilter();
        notifyDataSetChanged();
    }

    @Override
    public Cursor swapCursor(final Cursor newCursor) {
        final Cursor oldCursor = super.swapCursor(newCursor);
        rebuildFilter();
        if (mFilteredPositions != null) {
            notifyDataSetChanged();
        }
        return oldCursor;
    }

    private void rebuildFilter() {
        if (TextUtils.isEmpty(mSearchQuery) || !mDataValid || mCursor == null) {
            mFilteredPositions = null;
            return;
        }
        final List<Integer> matches = new ArrayList<>();
        final int nameIdx = mCursor.getColumnIndex(ConversationColumns.NAME);
        final int snippetIdx = mCursor.getColumnIndex(ConversationColumns.SNIPPET_TEXT);
        final int subjectIdx = mCursor.getColumnIndex(ConversationColumns.SUBJECT_TEXT);
        final int destIdx = mCursor.getColumnIndex(
                ConversationColumns.OTHER_PARTICIPANT_NORMALIZED_DESTINATION);
        final int count = mCursor.getCount();
        final Locale locale = Locale.getDefault();
        for (int i = 0; i < count; i++) {
            if (mCursor.moveToPosition(i)) {
                if (matchesColumn(nameIdx, locale)
                        || matchesColumn(snippetIdx, locale)
                        || matchesColumn(subjectIdx, locale)
                        || matchesColumn(destIdx, locale)) {
                    matches.add(i);
                }
            }
        }
        mFilteredPositions = matches;
    }

    private boolean matchesColumn(final int colIndex, final Locale locale) {
        if (colIndex < 0) {
            return false;
        }
        final String value = mCursor.getString(colIndex);
        return value != null && value.toLowerCase(locale).contains(mSearchQuery);
    }

    private int mapPosition(final int position) {
        return mFilteredPositions == null ? position : mFilteredPositions.get(position);
    }

    @Override
    public int getItemCount() {
        if (mFilteredPositions != null) {
            return mFilteredPositions.size();
        }
        return super.getItemCount();
    }

    @Override
    public long getItemId(final int position) {
        return super.getItemId(mapPosition(position));
    }

    @Override
    public void onBindViewHolder(@NonNull final ConversationListViewHolder holder,
            final int position) {
        super.onBindViewHolder(holder, mapPosition(position));
    }

    /**
     * @see com.android.messaging.ui.CursorRecyclerAdapter#bindViewHolder(
     * androidx.recyclerview.widget.RecyclerView.ViewHolder, android.content.Context,
     * android.database.Cursor)
     */
    @Override
    public void bindViewHolder(final ConversationListViewHolder holder, final Context context,
            final Cursor cursor) {
        final ConversationListItemView conversationListItemView = holder.mView;
        conversationListItemView.bind(cursor, mClivHostInterface);
    }

    @Override
    public ConversationListViewHolder createViewHolder(final Context context,
            final ViewGroup parent, final int viewType) {
        final LayoutInflater layoutInflater = LayoutInflater.from(context);
        final ConversationListItemView itemView =
                (ConversationListItemView) layoutInflater.inflate(
                        R.layout.conversation_list_item_view, parent, false);
        return new ConversationListViewHolder(itemView);
    }

    /**
     * ViewHolder that holds a ConversationListItemView.
     */
    public static class ConversationListViewHolder extends RecyclerView.ViewHolder {
        final ConversationListItemView mView;

        public ConversationListViewHolder(final ConversationListItemView itemView) {
            super(itemView);
            mView = itemView;
        }
    }
}
