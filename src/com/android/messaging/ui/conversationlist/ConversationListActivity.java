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

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.fragment.app.FragmentManager;

import com.android.messaging.R;
import com.android.messaging.datamodel.data.ConversationListData;
import com.android.messaging.datamodel.data.ConversationListItemData;
import com.android.messaging.ui.UIIntents;
import com.android.messaging.ui.contact.ContactPickerFragment.ContactPickerFragmentHost;
import com.android.messaging.ui.conversation.ConversationActivityUiState;
import com.android.messaging.ui.conversation.ConversationActivityUiState.ConversationActivityUiStateHost;
import com.android.messaging.ui.conversation.ConversationFragment;
import com.android.messaging.ui.conversation.ConversationFragment.ConversationFragmentHost;
import com.android.messaging.ui.conversation.ConversationPaneController;
import com.android.messaging.ui.conversationlist.MultiSelectActionModeCallback.SelectedConversation;
import com.android.messaging.util.Assert;
import com.android.messaging.util.Trace;
import com.android.messaging.util.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.Collection;

public class ConversationListActivity extends AbstractConversationListActivity
        implements ContactPickerFragmentHost, ConversationFragmentHost,
        ConversationActivityUiStateHost {
    private static final String SAVED_INSTANCE_STATE_UI_STATE_KEY = "detail_uistate";
    private static final String SAVED_INSTANCE_STATE_PREV_CONV_KEY = "detail_prev_conv";

    private MaterialToolbar mToolbar;
    private MaterialToolbar mDetailToolbar;
    private View mDetailEmptyState;
    private View mDetailContentContainer;

    private boolean mIsTwoPane;
    private ConversationPaneController mPaneController;
    private ConversationActivityUiState mDetailUiState;
    private String mPreviousConversationId;
    private boolean mInstanceStateSaved;
    private boolean mIsPaused;

    private MultiSelectActionModeCallback mListMultiSelectCallback;
    private ListToolbarActionMode mListActionMode;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        Trace.beginSection("ConversationListActivity.onCreate");
        setTheme(R.style.BugleTheme_ConversationListActivity);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.conversation_list_activity);

        mToolbar = findViewById(R.id.conversation_list_toolbar);
        mDetailToolbar = findViewById(R.id.conversation_toolbar);
        mDetailEmptyState = findViewById(R.id.detail_empty_state);
        mDetailContentContainer = findViewById(R.id.detail_content_container);
        mIsTwoPane = findViewById(R.id.detail_pane) != null;

        final FragmentManager fm = getSupportFragmentManager();
        mConversationListFragment = (ConversationListFragment) fm.findFragmentById(
                R.id.conversation_list_fragment_container);
        if (mConversationListFragment == null) {
            mConversationListFragment = ConversationListFragment.createConversationListFragment(null);
            fm.beginTransaction()
                    .add(R.id.conversation_list_fragment_container, mConversationListFragment)
                    .commit();
        }
        mConversationListFragment.setTwoPaneMode(mIsTwoPane);

        if (mIsTwoPane) {
            UiUtils.setStatusBarColor(this,
                    getResources().getColor(R.color.surface_container, getTheme()));
            setSupportActionBar(mDetailToolbar);
            mPaneController = new ConversationPaneController(this, fm, this, this);

            final View newChatButton = findViewById(R.id.empty_new_conversation_button);
            if (newChatButton != null) {
                newChatButton.setOnClickListener(v -> onCreateConversationClick());
            }

            if (savedInstanceState != null) {
                mDetailUiState = savedInstanceState.getParcelable(
                        SAVED_INSTANCE_STATE_UI_STATE_KEY, ConversationActivityUiState.class);
                mPreviousConversationId = savedInstanceState.getString(
                        SAVED_INSTANCE_STATE_PREV_CONV_KEY);
                if (mDetailUiState != null) {
                    mDetailUiState.setHost(this);
                }
            }
            mInstanceStateSaved = false;
            updateDetailUi(false /* animate */);
        } else {
            setSupportActionBar(mToolbar);
            ConversationPaneController.removeOrphanedDetailFragments(fm);
            invalidateActionBar();
        }
        Trace.endSection();
    }

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mIsTwoPane && mDetailUiState != null) {
            outState.putParcelable(SAVED_INSTANCE_STATE_UI_STATE_KEY, mDetailUiState.clone());
            outState.putString(SAVED_INSTANCE_STATE_PREV_CONV_KEY, mPreviousConversationId);
        }
        mInstanceStateSaved = true;
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (mPaneController != null) {
            mPaneController.onRestart();
        }
    }

    @Override
    protected void updateActionBar(final ActionBar actionBar) {
        if (!mIsTwoPane) {
            if (mToolbar != null) {
                mToolbar.setVisibility(View.GONE);
            }
            if (actionBar != null) {
                actionBar.hide();
            }
            if (mConversationListFragment != null) {
                mConversationListFragment.setSearchBarVisible(true);
            }
            if (actionBar != null) {
                super.updateActionBar(actionBar);
            }
        } else {
            if (mPaneController != null) {
                mPaneController.updateActionBar(actionBar, mDetailUiState);
            }
            if (actionBar != null) {
                super.updateActionBar(actionBar);
            }
        }
    }

    @Override
    protected MultiSelectActionModeCallback getListMultiSelectCallback() {
        return mIsTwoPane ? mListMultiSelectCallback : super.getListMultiSelectCallback();
    }

    @Override
    protected void startMultiSelectActionMode() {
        if (!mIsTwoPane) {
            super.startMultiSelectActionMode();
            return;
        }
        mListMultiSelectCallback = new MultiSelectActionModeCallback(this);
        mListActionMode = new ListToolbarActionMode(mListMultiSelectCallback);
        mToolbar.setTitle(null);
        mToolbar.getMenu().clear();
        mListMultiSelectCallback.onCreateActionMode(mListActionMode, mToolbar.getMenu());
        final Drawable closeIcon = ResourcesCompat.getDrawable(
                getResources(), R.drawable.ic_cancel_small_light, getTheme());
        if (closeIcon != null) {
            final Drawable wrapped = DrawableCompat.wrap(closeIcon.mutate());
            DrawableCompat.setTint(wrapped,
                    getResources().getColor(R.color.text_primary, getTheme()));
            mToolbar.setNavigationIcon(wrapped);
        } else {
            mToolbar.setNavigationIcon(R.drawable.ic_cancel_small_light);
        }
        mToolbar.setNavigationContentDescription(R.string.back);
        mToolbar.setNavigationOnClickListener(v -> exitMultiSelectState());
        mToolbar.setOnMenuItemClickListener(item ->
                mListMultiSelectCallback != null &&
                        mListMultiSelectCallback.onActionItemClicked(mListActionMode, item));
        mToolbar.setVisibility(View.VISIBLE);
        if (mConversationListFragment != null) {
            mConversationListFragment.setSearchBarVisible(false);
            mConversationListFragment.dismissFab();
        }
    }

    @Override
    protected void exitMultiSelectState() {
        if (!mIsTwoPane) {
            super.exitMultiSelectState();
            return;
        }
        if (mListMultiSelectCallback != null) {
            mListMultiSelectCallback.onDestroyActionMode(mListActionMode);
            mListMultiSelectCallback = null;
        }
        mListActionMode = null;
        if (mToolbar != null) {
            mToolbar.getMenu().clear();
            mToolbar.setVisibility(View.GONE);
        }
        if (mConversationListFragment != null) {
            mConversationListFragment.showFab();
            mConversationListFragment.setSearchBarVisible(true);
            mConversationListFragment.updateUi();
        }
    }

    @Override
    public ActionMode startActionMode(final ActionMode.Callback callback) {
        if (!mIsTwoPane) {
            if (mToolbar != null) {
                mToolbar.setVisibility(View.VISIBLE);
            }
            if (mConversationListFragment != null) {
                mConversationListFragment.setSearchBarVisible(false);
            }
        }
        return super.startActionMode(callback);
    }

    @Override
    public void dismissActionMode() {
        super.dismissActionMode();
        if (!mIsTwoPane) {
            if (mToolbar != null) {
                mToolbar.setVisibility(View.GONE);
            }
            if (mConversationListFragment != null) {
                mConversationListFragment.setSearchBarVisible(true);
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        mInstanceStateSaved = false;
        mIsPaused = false;
        // Invalidate the menu as items that are based on settings may have changed
        // while not in the app (e.g. Talkback enabled/disable affects new conversation
        // button)
        supportInvalidateOptionsMenu();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mIsPaused = true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (mDetailUiState != null) {
            mDetailUiState.setHost(null);
        }
    }

    @Override
    public void onDisplayHeightChanged(final int heightSpecification) {
        super.onDisplayHeightChanged(heightSpecification);
        if (mIsTwoPane) {
            invalidateActionBar();
        }
    }

    @Override
    public void onBackPressed() {
        if (isInConversationListSelectMode()) {
            exitMultiSelectState();
        } else if (getActionMode() != null) {
            dismissActionMode();
        } else if (mConversationListFragment != null && mConversationListFragment.onBackPressed()) {
            return;
        } else if (mIsTwoPane && mPaneController != null && mPaneController.onBackPressed()) {
            return;
        } else if (mIsTwoPane && mDetailUiState != null
                && mDetailUiState.shouldShowContactPickerFragment()) {
            onCancelContactPicker();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(final Menu menu) {
        if (super.onCreateOptionsMenu(menu)) {
            return true;
        }
        if (mIsTwoPane) {
            return false;
        }
        getMenuInflater().inflate(R.menu.conversation_list_fragment_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull final MenuItem menuItem) {
        int itemId = menuItem.getItemId();
        if (itemId == R.id.action_start_new_conversation) {
            onActionBarStartNewConversation();
            return true;
        } else if (itemId == R.id.action_settings) {
            onActionBarSettings();
            return true;
        } else if (itemId == R.id.action_show_archived) {
            onActionBarArchived();
            return true;
        } else if (itemId == R.id.action_show_blocked_contacts) {
            onActionBarBlockedParticipants();
            return true;
        } else if (mIsTwoPane && itemId == android.R.id.home) {
            if (super.onOptionsItemSelected(menuItem)) {
                return true;
            }
            onNavigationUpPressed();
            return true;
        }
        return super.onOptionsItemSelected(menuItem);
    }

    @Override
    public void onActionBarHome() {
        exitMultiSelectState();
    }

    @Override
    public void onConversationClick(final ConversationListData listData,
            final ConversationListItemData conversationListItemData,
            final boolean isLongClick,
            final ConversationListItemView conversationView) {
        if (!mIsTwoPane || isLongClick || isInConversationListSelectMode()) {
            super.onConversationClick(listData, conversationListItemData, isLongClick,
                    conversationView);
            return;
        }
        openConversationInDetailPane(conversationListItemData.getConversationId());
    }

    @Override
    public void onCreateConversationClick() {
        if (mIsTwoPane) {
            openNewConversationInDetailPane();
        } else {
            super.onCreateConversationClick();
        }
    }

    @Override
    public boolean isConversationSelected(final String conversationId) {
        if (isInConversationListSelectMode()) {
            return super.isConversationSelected(conversationId);
        }
        return mIsTwoPane
                && mDetailUiState != null
                && mDetailUiState.shouldShowConversationFragment()
                && TextUtils.equals(conversationId, mDetailUiState.getConversationId());
    }

    @Override
    protected void onConversationsDeleted(final Collection<SelectedConversation> conversations) {
        clearDetailIfMatches(conversations);
    }

    @Override
    protected void onConversationsArchived(final Iterable<SelectedConversation> conversations,
            final boolean isToArchive) {
        if (isToArchive) {
            clearDetailIfMatches(conversations);
        }
    }

    private void clearDetailIfMatches(final Iterable<SelectedConversation> conversations) {
        if (!mIsTwoPane || mDetailUiState == null) {
            return;
        }
        final String activeId = mDetailUiState.getConversationId();
        if (activeId == null) {
            return;
        }
        for (final SelectedConversation conv : conversations) {
            if (TextUtils.equals(activeId, conv.conversationId)) {
                clearDetailPane();
                return;
            }
        }
    }

    public void onActionBarStartNewConversation() {
        if (mIsTwoPane) {
            openNewConversationInDetailPane();
        } else {
            UIIntents.get().launchCreateNewConversationActivity(this, null);
        }
    }

    public void onActionBarSettings() {
        UIIntents.get().launchSettingsActivity(this);
    }

    public void onActionBarBlockedParticipants() {
        UIIntents.get().launchBlockedParticipantsActivity(this);
    }

    public void onActionBarArchived() {
        UIIntents.get().launchArchivedConversationsActivity(this);
    }

    @Override
    public boolean isSwipeAnimatable() {
        return !isInConversationListSelectMode();
    }

    @Override
    public void onWindowFocusChanged(final boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // When the screen is turned on, the last used activity gets resumed, but it gets
        // window focus only after the lock screen is unlocked.
        if (hasFocus && mConversationListFragment != null) {
            mConversationListFragment.setScrolledToNewestConversationIfNeeded();
        }
        if (mIsTwoPane && mPaneController != null) {
            mPaneController.onWindowFocusChanged(hasFocus);
        }
    }

    private void openConversationInDetailPane(@NonNull final String conversationId) {
        if (getActionMode() != null) {
            dismissActionMode();
        }
        if (mDetailUiState != null
                && mDetailUiState.shouldShowConversationFragment()
                && !mDetailUiState.shouldShowContactPickerFragment()
                && TextUtils.equals(mDetailUiState.getConversationId(), conversationId)) {
            return;
        }
        if (mDetailUiState != null) {
            mDetailUiState.setHost(null);
        }
        mPreviousConversationId = null;
        mDetailUiState = new ConversationActivityUiState(conversationId);
        mDetailUiState.setHost(this);
        updateDetailUi(false /* animate */);
        if (mConversationListFragment != null) {
            mConversationListFragment.updateUi();
        }
    }

    private void openNewConversationInDetailPane() {
        if (getActionMode() != null) {
            dismissActionMode();
        }
        if (mDetailUiState != null && mDetailUiState.shouldShowConversationFragment()) {
            mPreviousConversationId = mDetailUiState.getConversationId();
        } else {
            mPreviousConversationId = null;
        }
        if (mDetailUiState != null) {
            mDetailUiState.setHost(null);
        }
        mDetailUiState = new ConversationActivityUiState(null /* conversationId */);
        mDetailUiState.setHost(this);
        updateDetailUi(false /* animate */);
        if (mConversationListFragment != null) {
            mConversationListFragment.updateUi();
        }
    }

    private void onCancelContactPicker() {
        final String prevId = mPreviousConversationId;
        mPreviousConversationId = null;
        if (!TextUtils.isEmpty(prevId)) {
            openConversationInDetailPane(prevId);
        } else {
            clearDetailPane();
        }
    }

    private void clearDetailPane() {
        if (getActionMode() != null) {
            dismissActionMode();
        }
        if (mDetailUiState != null) {
            mDetailUiState.setHost(null);
            mDetailUiState = null;
        }
        mPreviousConversationId = null;
        updateDetailUi(false /* animate */);
        if (mConversationListFragment != null) {
            mConversationListFragment.updateUi();
        }
    }

    private void updateDetailUi(final boolean animate) {
        if (!mIsTwoPane || mInstanceStateSaved || mIsPaused || mPaneController == null) {
            return;
        }
        final boolean hasDetail = mDetailUiState != null;
        if (mDetailEmptyState != null) {
            mDetailEmptyState.setVisibility(hasDetail ? View.GONE : View.VISIBLE);
        }
        if (mDetailContentContainer != null) {
            mDetailContentContainer.setVisibility(hasDetail ? View.VISIBLE : View.GONE);
        }
        mPaneController.syncFragments(mDetailUiState, null /* intent */, animate);
        supportInvalidateOptionsMenu();
        invalidateActionBar();
    }

    private void onNavigationUpPressed() {
        final ConversationFragment conversationFragment =
                mPaneController != null ? mPaneController.getConversationFragment() : null;
        if (conversationFragment != null && conversationFragment.onNavigationUpPressed()) {
            return;
        }
        onFinishCurrentConversation();
    }

    @Override
    public void onGetOrCreateNewConversation(final String conversationId) {
        Assert.isTrue(conversationId != null);
        if (mDetailUiState != null) {
            mDetailUiState.onGetOrCreateConversation(conversationId);
        }
        if (mConversationListFragment != null) {
            mConversationListFragment.updateUi();
        }
    }

    @Override
    public void onBackButtonPressed() {
        if (mDetailUiState != null && mDetailUiState.shouldShowContactPickerFragment()) {
            onCancelContactPicker();
        } else {
            onBackPressed();
        }
    }

    @Override
    public void onInitiateAddMoreParticipants() {
        if (mDetailUiState != null) {
            mDetailUiState.onAddMoreParticipants();
        }
    }

    @Override
    public void onParticipantCountChanged(final boolean canAddMoreParticipants) {
        if (mDetailUiState != null) {
            mDetailUiState.onParticipantCountUpdated(canAddMoreParticipants);
        }
    }

    @Override
    public void onStartComposeMessage() {
        if (mDetailUiState != null) {
            mDetailUiState.onStartMessageCompose();
        }
    }

    @Override
    public void onConversationMetadataUpdated() {
        invalidateActionBar();
    }

    @Override
    public boolean isActiveAndFocused() {
        return !mIsPaused && hasWindowFocus();
    }

    @Override
    public void onConversationContactPickerUiStateChanged(final int oldState, final int newState,
            final boolean animate) {
        Assert.isTrue(oldState != newState);
        updateDetailUi(animate);
        if (mConversationListFragment != null) {
            mConversationListFragment.updateUi();
        }
    }

    @Override
    public void onFinishCurrentConversation() {
        clearDetailPane();
    }

    @Override
    public boolean shouldResumeComposeMessage() {
        return mDetailUiState != null && mDetailUiState.shouldResumeComposeMessage();
    }

    @Override
    public boolean isTwoPane() {
        return mIsTwoPane;
    }

    /**
     * Scopes {@link MultiSelectActionModeCallback} directly to the left-pane
     * {@link MaterialToolbar} in two-pane mode so it does not collide with
     * right-pane {@link ConversationFragment} ActionBar / ActionMode state.
     */
    private class ListToolbarActionMode extends ActionMode {
        private final Callback mCallback;
        private CharSequence mTitle;
        private CharSequence mSubtitle;
        private View mCustomView;

        ListToolbarActionMode(final Callback callback) {
            mCallback = callback;
        }

        @Override
        public void setTitle(final CharSequence title) {
            mTitle = title;
            if (mToolbar != null) {
                mToolbar.setTitle(title);
            }
        }

        @Override
        public void setTitle(final int resId) {
            setTitle(getResources().getString(resId));
        }

        @Override
        public void setSubtitle(final CharSequence subtitle) {
            mSubtitle = subtitle;
            if (mToolbar != null) {
                mToolbar.setSubtitle(subtitle);
            }
        }

        @Override
        public void setSubtitle(final int resId) {
            setSubtitle(getResources().getString(resId));
        }

        @Override
        public void setCustomView(final View view) {
            mCustomView = view;
        }

        @Override
        public void invalidate() {
            if (mToolbar != null) {
                mCallback.onPrepareActionMode(this, mToolbar.getMenu());
            }
        }

        @Override
        public void finish() {
            exitMultiSelectState();
        }

        @Override
        public Menu getMenu() {
            return mToolbar != null ? mToolbar.getMenu() : null;
        }

        @Override
        public CharSequence getTitle() {
            return mTitle;
        }

        @Override
        public CharSequence getSubtitle() {
            return mSubtitle;
        }

        @Override
        public View getCustomView() {
            return mCustomView;
        }

        @Override
        public MenuInflater getMenuInflater() {
            return ConversationListActivity.this.getMenuInflater();
        }
    }
}
