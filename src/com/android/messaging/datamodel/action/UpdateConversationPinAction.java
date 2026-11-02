/*
 * Copyright (C) 2015 The Android Open Source Project
 * Copyright (C) 2024 The LineageOS Project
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
package com.android.messaging.datamodel.action;

import android.content.ContentValues;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.android.messaging.datamodel.DataModel;
import com.android.messaging.datamodel.DatabaseHelper;
import com.android.messaging.datamodel.DatabaseWrapper;
import com.android.messaging.datamodel.MessagingContentProvider;
import com.android.messaging.util.Assert;

public class UpdateConversationPinAction extends Action {

    public static void pinConversation(final String conversationId) {
        final UpdateConversationPinAction action =
                new UpdateConversationPinAction(conversationId, true /* isPinned */);
        action.start();
    }

    public static void unpinConversation(final String conversationId) {
        final UpdateConversationPinAction action =
                new UpdateConversationPinAction(conversationId, false /* isPinned */);
        action.start();
    }

    private static final String KEY_CONVERSATION_ID = "conversation_id";
    private static final String KEY_IS_PINNED = "is_pinned";

    protected UpdateConversationPinAction(
            final String conversationId, final boolean isPinned) {
        Assert.isTrue(!TextUtils.isEmpty(conversationId));
        actionParameters.putString(KEY_CONVERSATION_ID, conversationId);
        actionParameters.putBoolean(KEY_IS_PINNED, isPinned);
    }

    @Override
    protected Object executeAction() {
        final String conversationId = actionParameters.getString(KEY_CONVERSATION_ID);
        final boolean isPinned = actionParameters.getBoolean(KEY_IS_PINNED);

        final DatabaseWrapper db = DataModel.get().getDatabase();
        db.beginTransaction();
        try {
            final ContentValues values = new ContentValues();
            values.put("is_pinned", isPinned ? 1 : 0);
            db.update(DatabaseHelper.CONVERSATIONS_TABLE, values,
                    DatabaseHelper.ConversationColumns._ID + "=?",
                    new String[] { conversationId });
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        MessagingContentProvider.notifyConversationListChanged();
        MessagingContentProvider.notifyConversationMetadataChanged(conversationId);
        return null;
    }

    protected UpdateConversationPinAction(final Parcel in) {
        super(in);
    }

    public static final Parcelable.Creator<UpdateConversationPinAction> CREATOR
            = new Parcelable.Creator<>() {
        @Override
        public UpdateConversationPinAction createFromParcel(final Parcel in) {
            return new UpdateConversationPinAction(in);
        }

        @Override
        public UpdateConversationPinAction[] newArray(final int size) {
            return new UpdateConversationPinAction[size];
        }
    };

    @Override
    public void writeToParcel(@NonNull final Parcel parcel, final int flags) {
        writeActionToParcel(parcel, flags);
    }
}
