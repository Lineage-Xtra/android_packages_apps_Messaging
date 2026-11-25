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
import com.android.messaging.datamodel.DataModel;
import com.android.messaging.datamodel.DatabaseHelper;
import com.android.messaging.datamodel.DatabaseHelper.ConversationColumns;
import com.android.messaging.datamodel.DatabaseHelper.MessageColumns;
import com.android.messaging.datamodel.DatabaseHelper.PartColumns;
import com.android.messaging.datamodel.DatabaseWrapper;
import com.android.messaging.ui.CursorRecyclerAdapter;
import com.android.messaging.util.ThreadUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Provides an interface to expose Conversation List Cursor data to a UI widget like a ListView.
 */
public class ConversationListAdapter
        extends CursorRecyclerAdapter<ConversationListAdapter.ConversationListViewHolder> {

    private static final ExecutorService sSearchExecutor = Executors.newSingleThreadExecutor();

    private final ConversationListItemView.HostInterface mClivHostInterface;
    private String mSearchQuery = "";
    private List<Integer> mFilteredPositions;
    private Map<String, String> mMatchedMessageSnippets = Collections.emptyMap();
    private long mSearchGeneration;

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
        mSearchGeneration++;
        mMatchedMessageSnippets = Collections.emptyMap();
        rebuildFilter();
        notifyDataSetChanged();
        if (!TextUtils.isEmpty(mSearchQuery)) {
            startMessageHistorySearch(mSearchGeneration, mSearchQuery);
        }
    }

    @Override
    public Cursor swapCursor(final Cursor newCursor) {
        final Cursor oldCursor = super.swapCursor(newCursor);
        rebuildFilter();
        if (mFilteredPositions != null) {
            notifyDataSetChanged();
        }
        if (!TextUtils.isEmpty(mSearchQuery)) {
            startMessageHistorySearch(++mSearchGeneration, mSearchQuery);
        }
        return oldCursor;
    }

    private void startMessageHistorySearch(final long generation, final String query) {
        sSearchExecutor.execute(() -> {
            final Map<String, String> matched = queryMatchingConversations(query);
            ThreadUtil.getMainThreadHandler().post(() -> {
                if (generation != mSearchGeneration || !TextUtils.equals(mSearchQuery, query)) {
                    return;
                }
                mMatchedMessageSnippets = matched;
                rebuildFilter();
                notifyDataSetChanged();
            });
        });
    }

    private static Map<String, String> queryMatchingConversations(final String query) {
        final Map<String, String> matched = new HashMap<>();
        final DatabaseWrapper db = DataModel.get().getDatabase();
        if (db == null || TextUtils.isEmpty(query)) {
            return matched;
        }
        final String likePattern = "%" + escapeLike(query) + "%";
        try (Cursor partsCursor = db.query(
                DatabaseHelper.PARTS_TABLE,
                new String[] { PartColumns.CONVERSATION_ID, PartColumns.TEXT },
                PartColumns.TEXT + " LIKE ? ESCAPE '\\'",
                new String[] { likePattern },
                null,
                null,
                PartColumns.TIMESTAMP + " DESC")) {
            if (partsCursor != null) {
                while (partsCursor.moveToNext()) {
                    final String convId = partsCursor.getString(0);
                    final String text = partsCursor.getString(1);
                    if (!TextUtils.isEmpty(convId) && !TextUtils.isEmpty(text)) {
                        matched.putIfAbsent(convId, text);
                    }
                }
            }
        }
        try (Cursor msgCursor = db.query(
                DatabaseHelper.MESSAGES_TABLE,
                new String[] { MessageColumns.CONVERSATION_ID, MessageColumns.MMS_SUBJECT },
                MessageColumns.MMS_SUBJECT + " LIKE ? ESCAPE '\\'",
                new String[] { likePattern },
                null,
                null,
                MessageColumns.RECEIVED_TIMESTAMP + " DESC")) {
            if (msgCursor != null) {
                while (msgCursor.moveToNext()) {
                    final String convId = msgCursor.getString(0);
                    final String subject = msgCursor.getString(1);
                    if (!TextUtils.isEmpty(convId) && !TextUtils.isEmpty(subject)) {
                        matched.putIfAbsent(convId, subject);
                    }
                }
            }
        }
        return matched;
    }

    private static String escapeLike(final String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private void rebuildFilter() {
        if (TextUtils.isEmpty(mSearchQuery) || !mDataValid || mCursor == null) {
            mFilteredPositions = null;
            return;
        }
        final List<Integer> matches = new ArrayList<>();
        final int idIdx = mCursor.getColumnIndex(ConversationColumns._ID);
        final int nameIdx = mCursor.getColumnIndex(ConversationColumns.NAME);
        final int snippetIdx = mCursor.getColumnIndex(ConversationColumns.SNIPPET_TEXT);
        final int subjectIdx = mCursor.getColumnIndex(ConversationColumns.SUBJECT_TEXT);
        final int showDraftIdx = mCursor.getColumnIndex(ConversationColumns.SHOW_DRAFT);
        final int draftSnippetIdx = mCursor.getColumnIndex(ConversationColumns.DRAFT_SNIPPET_TEXT);
        final int draftSubjectIdx = mCursor.getColumnIndex(ConversationColumns.DRAFT_SUBJECT_TEXT);
        final int destIdx = mCursor.getColumnIndex(
                ConversationColumns.OTHER_PARTICIPANT_NORMALIZED_DESTINATION);
        final int count = mCursor.getCount();
        final Locale locale = Locale.getDefault();
        for (int i = 0; i < count; i++) {
            if (mCursor.moveToPosition(i)) {
                final String convId = idIdx >= 0 ? mCursor.getString(idIdx) : null;
                final boolean matchesHistory =
                        convId != null && mMatchedMessageSnippets.containsKey(convId);
                final boolean hasDraft = showDraftIdx >= 0 && mCursor.getInt(showDraftIdx) == 1;
                if (matchesHistory
                        || matchesColumn(mCursor, nameIdx, locale)
                        || matchesColumn(mCursor, snippetIdx, locale)
                        || matchesColumn(mCursor, subjectIdx, locale)
                        || (hasDraft && (matchesColumn(mCursor, draftSnippetIdx, locale)
                                || matchesColumn(mCursor, draftSubjectIdx, locale)))
                        || matchesColumn(mCursor, destIdx, locale)) {
                    matches.add(i);
                }
            }
        }
        mFilteredPositions = matches;
    }

    private boolean matchesColumn(final Cursor cursor, final int colIndex, final Locale locale) {
        if (colIndex < 0) {
            return false;
        }
        final String value = cursor.getString(colIndex);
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
        String searchSnippetOverride = null;
        if (!TextUtils.isEmpty(mSearchQuery) && !mMatchedMessageSnippets.isEmpty()) {
            final Locale locale = Locale.getDefault();
            final int idIdx = cursor.getColumnIndex(ConversationColumns._ID);
            final int snippetIdx = cursor.getColumnIndex(ConversationColumns.SNIPPET_TEXT);
            final int showDraftIdx = cursor.getColumnIndex(ConversationColumns.SHOW_DRAFT);
            final int draftSnippetIdx = cursor.getColumnIndex(
                    ConversationColumns.DRAFT_SNIPPET_TEXT);
            final boolean hasDraft = showDraftIdx >= 0 && cursor.getInt(showDraftIdx) == 1;
            final boolean latestSnippetMatches = matchesColumn(cursor, snippetIdx, locale)
                    || (hasDraft && matchesColumn(cursor, draftSnippetIdx, locale));
            if (!latestSnippetMatches && idIdx >= 0) {
                final String convId = cursor.getString(idIdx);
                searchSnippetOverride = mMatchedMessageSnippets.get(convId);
            }
        }
        conversationListItemView.bind(cursor, mClivHostInterface, searchSnippetOverride);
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
