package com.liskovsoft.mediaserviceinterfaces.oauth;

/** Account identity, selection state and profile storage keys. */
public interface Account {
    int getId();
    String getName();
    String getEmail();
    String getAvatarImageUrl();
    boolean isSelected();
    boolean isEmpty();

    default String getLegacyPinKey() { return null; }

    default String getProfileKey() {
        return profileHash(getName() + (char) 0 + getEmail() + (char) 0 + getId());
    }

    static String profileHash(String identity) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String hex = "0123456789abcdef";
            StringBuilder result = new StringBuilder("yt2_");
            for (byte b : digest) result.append(hex.charAt((b & 255) >>> 4)).append(hex.charAt(b & 15));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
