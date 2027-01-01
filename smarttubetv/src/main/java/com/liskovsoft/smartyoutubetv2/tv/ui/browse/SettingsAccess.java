package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

/** A successful challenge grants one visit to one profile's settings only. */
final class SettingsAccess {
    private long generation;
    private String record;
    private Object account;
    long invalidate() {
        record=null;
        account=null;
        return ++generation;
    }
    boolean sameVisit(long visit,String saved,String current,Object owner,Object selected) {
        return generation==visit && owner==selected && (saved==null ? current==null : saved.equals(current));
    }
    boolean accept(long challenge,String verifiedRecord,Object verifiedAccount) {
        if (challenge!=generation) return false;
        generation++;
        record=verifiedRecord;
        account=verifiedAccount;
        return true;
    }
    boolean allowed(String password,Object currentAccount,boolean inSettings) {
        return password==null || (inSettings && currentAccount==account && password.equals(record));
    }
}
