package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Stable page IDs keep scroll positions independent of the navigation order. */
final class PhoneTabs {
    static final int DOWNLOADS=7, SHORTS=11, PROFILE=12, TRENDING=13;
    static final List<Integer> ALL=Collections.unmodifiableList(Arrays.asList(0,1,2,3,DOWNLOADS,SHORTS,PROFILE,TRENDING));
    static final List<Integer> DEFAULTS=Collections.unmodifiableList(Arrays.asList(0,1,2,3,DOWNLOADS));
    private final List<Integer> shown=new ArrayList<>();
    PhoneTabs(String saved){
        for(String token:saved.split(",")){
            for(Integer id:ALL)if(token.equals(id.toString()) && !shown.contains(id))shown.add(id);
        }
        if(shown.isEmpty())shown.addAll(DEFAULTS);
    }
    int size(){return shown.size();}
    int index(int page){return shown.indexOf(page);}
    int page(int index){return shown.get(index);}
    void move(int page,int delta){
        int at=index(page);
        if(at>=0 && at+delta>=0 && at+delta<size())Collections.swap(shown,at,at+delta);
    }
    void toggle(int page){
        if(!ALL.contains(page))return;
        if(index(page)<0)shown.add(page);
        else if(size()>1)shown.remove(Integer.valueOf(page));
    }
    String save(){
        StringBuilder value=new StringBuilder();
        for(int id:shown){
            if(value.length()>0)value.append(',');
            value.append(id);
        }
        return value.toString();
    }
}
