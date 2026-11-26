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

import android.content.Intent;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.android.messaging.R;
import com.android.messaging.datamodel.data.MessageData;
import com.android.messaging.ui.UIIntents;
import com.android.messaging.ui.contact.ContactPickerFragment;
import com.android.messaging.ui.contact.ContactPickerFragment.ContactPickerFragmentHost;
import com.android.messaging.ui.conversation.ConversationFragment.ConversationFragmentHost;
import com.android.messaging.util.Assert;

/**
 * Shared coordinator that manages {@link ConversationFragment} and
 * {@link ContactPickerFragment} inside {@link R.id.conversation_fragment_container}
 * and {@link R.id.contact_picker_fragment_container} for both single-pane
 * {@link ConversationActivity} and two-pane {@link com.android.messaging.ui.conversationlist.ConversationListActivity}.
 */
public class ConversationPaneController {
    private final FragmentActivity mActivity;
    private final FragmentManager mFragmentManager;
    private final ContactPickerFragmentHost mContactPickerHost;
    private final ConversationFragmentHost mConversationHost;

    public ConversationPaneController(
            @NonNull final FragmentActivity activity,
            @NonNull final FragmentManager fragmentManager,
            @NonNull final ContactPickerFragmentHost contactPickerHost,
            @NonNull final ConversationFragmentHost conversationHost) {
        mActivity = activity;
        mFragmentManager = fragmentManager;
        mContactPickerHost = contactPickerHost;
        mConversationHost = conversationHost;
    }

    @Nullable
    public ContactPickerFragment getContactPicker() {
        return (ContactPickerFragment) mFragmentManager.findFragmentByTag(
                ContactPickerFragment.FRAGMENT_TAG);
    }

    @Nullable
    public ConversationFragment getConversationFragment() {
        return (ConversationFragment) mFragmentManager.findFragmentByTag(
                ConversationFragment.FRAGMENT_TAG);
    }

    public void syncFragments(@Nullable final ConversationActivityUiState uiState,
            @Nullable final Intent intent, final boolean animate) {
        final FragmentTransaction fragmentTransaction = mFragmentManager.beginTransaction();

        ConversationFragment conversationFragment = getConversationFragment();
        ContactPickerFragment contactPickerFragment = getContactPicker();

        if (uiState == null) {
            if (conversationFragment != null) {
                fragmentTransaction.remove(conversationFragment);
            }
            if (contactPickerFragment != null) {
                fragmentTransaction.remove(contactPickerFragment);
            }
            fragmentTransaction.commit();
            return;
        }

        final String conversationId = uiState.getConversationId();
        final boolean needConversationFragment = uiState.shouldShowConversationFragment();
        final boolean needContactPickerFragment = uiState.shouldShowContactPickerFragment();

        if (needConversationFragment) {
            Assert.notNull(conversationId);
            if (conversationFragment != null && !TextUtils.equals(
                    conversationFragment.getConversationId(), conversationId)) {
                fragmentTransaction.remove(conversationFragment);
                conversationFragment = null;
            }
            if (conversationFragment == null) {
                conversationFragment = new ConversationFragment();
                fragmentTransaction.add(R.id.conversation_fragment_container,
                        conversationFragment, ConversationFragment.FRAGMENT_TAG);
            }
            final MessageData draftData = intent != null ? intent.getParcelableExtra(
                    UIIntents.UI_INTENT_EXTRA_DRAFT_DATA, MessageData.class) : null;
            if (!needContactPickerFragment && intent != null) {
                // Once the user has committed the audience, remove the draft data from the
                // intent to prevent reuse.
                intent.removeExtra(UIIntents.UI_INTENT_EXTRA_DRAFT_DATA);
            }
            conversationFragment.setHost(mConversationHost);
            conversationFragment.setConversationInfo(mActivity, conversationId, draftData);
        } else if (conversationFragment != null) {
            // Don't save draft to DB when removing conversation fragment and switching to
            // contact picking mode. The draft is intended for the new group.
            conversationFragment.suppressWriteDraft();
            fragmentTransaction.remove(conversationFragment);
        }

        if (needContactPickerFragment) {
            if (contactPickerFragment == null) {
                contactPickerFragment = new ContactPickerFragment();
                fragmentTransaction.add(R.id.contact_picker_fragment_container,
                        contactPickerFragment, ContactPickerFragment.FRAGMENT_TAG);
            }
            contactPickerFragment.setHost(mContactPickerHost);
            contactPickerFragment.setContactPickingMode(uiState.getDesiredContactPickingMode(),
                    animate);
        } else if (contactPickerFragment != null) {
            fragmentTransaction.remove(contactPickerFragment);
        }

        fragmentTransaction.commit();
    }

    public void updateActionBar(@Nullable final ActionBar actionBar,
            @Nullable final ConversationActivityUiState uiState) {
        if (actionBar == null) {
            return;
        }
        if (uiState == null) {
            actionBar.hide();
            return;
        }
        final ConversationFragment conversation = getConversationFragment();
        final ContactPickerFragment contactPicker = getContactPicker();
        if (contactPicker != null && uiState.shouldShowContactPickerFragment()) {
            contactPicker.updateActionBar(actionBar);
        } else if (conversation != null && uiState.shouldShowConversationFragment()) {
            conversation.updateActionBar(actionBar);
        }
    }

    public void onRestart() {
        final ConversationFragment conversationFragment = getConversationFragment();
        if (conversationFragment != null) {
            conversationFragment.onRestart();
        }
    }

    public void onWindowFocusChanged(final boolean hasFocus) {
        final ConversationFragment conversationFragment = getConversationFragment();
        if (hasFocus && conversationFragment != null) {
            conversationFragment.setConversationFocus();
        }
    }

    public boolean onBackPressed() {
        final ConversationFragment conversationFragment = getConversationFragment();
        return conversationFragment != null && conversationFragment.onBackPressed();
    }

    public static void removeOrphanedDetailFragments(@NonNull final FragmentManager fragmentManager) {
        final ConversationFragment conversationFragment = (ConversationFragment)
                fragmentManager.findFragmentByTag(ConversationFragment.FRAGMENT_TAG);
        final ContactPickerFragment contactPickerFragment = (ContactPickerFragment)
                fragmentManager.findFragmentByTag(ContactPickerFragment.FRAGMENT_TAG);
        if (conversationFragment == null && contactPickerFragment == null) {
            return;
        }
        final FragmentTransaction transaction = fragmentManager.beginTransaction();
        if (conversationFragment != null) {
            transaction.remove(conversationFragment);
        }
        if (contactPickerFragment != null) {
            transaction.remove(contactPickerFragment);
        }
        transaction.commitNowAllowingStateLoss();
    }
}
