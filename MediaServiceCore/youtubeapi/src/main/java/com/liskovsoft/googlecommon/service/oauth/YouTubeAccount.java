package com.liskovsoft.googlecommon.service.oauth;

import androidx.annotation.NonNull;
import com.liskovsoft.mediaserviceinterfaces.oauth.Account;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.googlecommon.common.models.auth.info.AccountInt;
import com.liskovsoft.googlecommon.common.helpers.YouTubeHelper;

public class YouTubeAccount implements Account {
    private int mId;
    private String mProfileKey;
    private String mLegacyPinKey;
    private String mName;
    private String mEmail;
    private String mImageUrl;
    private boolean mIsSelected;
    private String mRefreshToken;
    private boolean mHasChannel;
    private String mPageIdToken;
    private String mChannelName;

    @Override
    public String getProfileKey() {
        if (mProfileKey != null) return mProfileKey;
        if (mPageIdToken != null && !mPageIdToken.isEmpty()) return Account.profileHash("page:" + mPageIdToken);
        if (mChannelName != null && !mChannelName.isEmpty()) return Account.profileHash("handle:" + mChannelName);
        return Account.super.getProfileKey();
    }

    @Override public String getLegacyPinKey() { return mLegacyPinKey; }

    // A unique existing owner keeps all existing files, including pre-channel keys.
    // Never assign an ambiguous directory to either account. Retain the old lock
    // as a fallback until each account explicitly sets or clears its own PIN.
    public static void preserveUniqueScopes(java.util.List<Account> restored) {
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        for (Account account : restored) {
            YouTubeAccount owner = (YouTubeAccount) account;
            String key = owner.storedScope();
            Integer count = counts.get(key);
            counts.put(key, count == null ? 1 : count + 1);
        }
        for (Account account : restored) {
            YouTubeAccount owner = (YouTubeAccount) account;
            String key = owner.storedScope();
            if (counts.get(key) == 1) {
                owner.mProfileKey = key;
            } else {
                owner.mLegacyPinKey = key;
                owner.mProfileKey = null;
                String distinct = owner.getProfileKey();
                owner.mProfileKey = key.equals(distinct) ? Account.profileHash("primary:" + key) : distinct;
            }
        }
    }

    private String storedScope() {
        return mProfileKey != null ? mProfileKey : Account.super.getProfileKey();
    }

    public static YouTubeAccount from(AccountInt accountInt) {
        YouTubeAccount account = new YouTubeAccount();
        
        account.mName = accountInt.getName();
        account.mEmail = accountInt.getEmail();
        account.mImageUrl = YouTubeHelper.findOptimalResThumbnailUrl(accountInt.getThumbnails());
        account.mIsSelected = accountInt.isSelected();
        account.mHasChannel = accountInt.hasChannel();
        account.mPageIdToken = accountInt.getPageIdToken();
        account.mChannelName = accountInt.getChannelName();

        return account;
    }

    public static YouTubeAccount from(String spec) {
        if (spec == null) {
            return null;
        }

        String[] split = Helpers.splitData(spec);

        YouTubeAccount account = new YouTubeAccount();

        account.mId = Helpers.parseInt(split, 0);
        account.mName = Helpers.parseStr(split, 1);
        account.mImageUrl = Helpers.parseStr(split, 2);
        account.mIsSelected = Helpers.parseBoolean(split, 3);
        account.mRefreshToken = Helpers.parseStr(split, 4);
        account.mEmail = Helpers.parseStr(split, 5);
        account.mHasChannel = Helpers.parseBoolean(split, 6, true);
        account.mPageIdToken = Helpers.parseStr(split, 7);
        account.mChannelName = Helpers.parseStr(split, 8);
        String key = Helpers.parseStr(split, 9);
        if (key != null && key.matches("yt2_[0-9a-f]{64}")) account.mProfileKey = key;

        String oldPin = Helpers.parseStr(split, 10);
        if (oldPin != null && oldPin.matches("yt2_[0-9a-f]{64}")) account.mLegacyPinKey = oldPin;

        account.mImageUrl = YouTubeHelper.avatarBlockFix(account.mImageUrl);

        if (account.mRefreshToken == null) { // the account is broken
            return null;
        }

        return account;
    }

    public static YouTubeAccount fromToken(String token) {
        YouTubeAccount account = new YouTubeAccount();

        account.mRefreshToken = token;
        account.mIsSelected = true;

        return account;
    }

    @NonNull
    @Override
    public String toString() {
        return Helpers.mergeData(mId, mName, mImageUrl, mIsSelected, mRefreshToken, mEmail, mHasChannel, mPageIdToken, mChannelName, getProfileKey(), mLegacyPinKey);
    }

    @Override
    public int getId() {
        return mId;
    }

    @Override
    public String getName() {
        return mName;
    }

    @Override
    public String getEmail() {
        return mEmail;
    }

    @Override
    public String getAvatarImageUrl() {
        return mImageUrl;
    }

    @Override
    public boolean isSelected() {
        return mIsSelected;
    }

    @Override
    public boolean isEmpty() {
        return getName() == null && getEmail() == null;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof YouTubeAccount) {
            YouTubeAccount account = (YouTubeAccount) obj;
            String token = account.getRefreshToken();
            String pageId = account.getPageIdToken();
            String name = account.getName();
            String email = account.getEmail();
            String channel = account.getChannelName();
            if (pageId != null && getPageIdToken() != null) return pageId.equals(getPageIdToken());
            boolean tokenEquals = token != null && Helpers.equals(token, getRefreshToken());
            boolean pageIdEquals = Helpers.equals(pageId, getPageIdToken());
            boolean nameEquals = Helpers.equals(name, getName());
            boolean emailEquals = email == null || getEmail() == null || Helpers.equals(email, getEmail());
            boolean channelEquals = channel == null || getChannelName() == null || Helpers.equals(channel, getChannelName());
            if (!pageIdEquals && (channel == null || getChannelName() == null)) return false;
            return channelEquals && ((tokenEquals && pageIdEquals) || (nameEquals && emailEquals));
        }

        return super.equals(obj);
    }

    public String getChannelName() {
        return mChannelName;
    }

    public String getRefreshToken() {
        return mRefreshToken;
    }

    public void setRefreshToken(String token) {
        mRefreshToken = token;
    }

    public void setSelected(boolean selected) {
        mIsSelected = selected;
    }

    /**
     * Every YouTube account has a channel<br/>
     * This method could be served as a simple testing<br/>
     * whether the account is belongs to YouTube
     */
    public boolean hasChannel() {
        return mHasChannel;
    }

    /**
     * This token token used along with the access token to support restricted videos
     */
    public String getPageIdToken() {
        return mPageIdToken;
    }

    public void merge(Account account) {
        if (!equals(account)) {
            return;
        }

        YouTubeAccount originAccount = (YouTubeAccount) account;

        // The incoming account replaces the stored record during syncStorage.
        // Keep its existing scope when an email or other metadata is filled in.
        if (!originAccount.isEmpty()) {
            mProfileKey = originAccount.getProfileKey();
            mLegacyPinKey = originAccount.getLegacyPinKey();
        }

        if (mRefreshToken == null) {
            mRefreshToken = originAccount.getRefreshToken();
        }
        if (mPageIdToken == null) {
            mPageIdToken = originAccount.getPageIdToken();
        }
        if (mEmail == null) {
            mEmail = originAccount.getEmail();
        }
    }
}
