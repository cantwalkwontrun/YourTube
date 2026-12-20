package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class FilterExchangeTest {
    private JSONObject make() throws Exception {
        JSONObject src=new JSONObject().put("channels",new JSONObject()).put("percent",90)
           .put("films",0).put("views",0);
        for(String k:new String[]{"watched","fresh","shorts","live","upcoming"})src.put(k,false);
        for(HomeFilters.Rule r:HomeFilters.Rule.values())src.put(r.key,false);
        return src;
    }
    @Test public void initialMergeKeepsBothSetsAndUsesSavedPhoneChoices() throws Exception {
        JSONObject phone=make().put("percent",80), tv=make().put("shorts",true);
        phone.getJSONObject("channels").put("phone",new JSONObject().put("age",24))
             .put("both",new JSONObject().put("age",-1));
        tv.getJSONObject("channels").put("tv",new JSONObject().put("age",72))
             .put("both",new JSONObject().put("age",48));
        JSONObject combined=FilterExchange.initial(tv,phone,new JSONObject().put("percent",80));
        assertEquals(3,combined.getJSONObject("channels").length());
        assertEquals(-1,combined.getJSONObject("channels").getJSONObject("both").getInt("age"));
        assertEquals(80,combined.getInt("percent"));
        assertTrue(combined.getBoolean("shorts"));
        assertEquals(2,tv.getJSONObject("channels").length());
        FilterExchange.apply(tv,FilterExchange.diff(tv,combined));
        assertEquals(0,FilterExchange.diff(tv,combined).length());
    }
    @Test public void emptyTvCannotWipeImportedPhoneRules() throws Exception {
        JSONObject phone=make(),tv=make();
        for(int i=0;i<28;i++)phone.getJSONObject("channels").put("id"+i,new JSONObject().put("age",168));
        JSONObject merged=FilterExchange.initial(tv,phone,new JSONObject());
        assertEquals(28,merged.getJSONObject("channels").length());
        FilterExchange.apply(tv,FilterExchange.diff(tv,merged));
        assertEquals(28,tv.getJSONObject("channels").length());
        assertEquals(28,FilterExchange.initial(tv,make(),new JSONObject()).getJSONObject("channels").length());
    }
    @Test public void allowList() throws Exception {
        JSONObject src=make().put("device","x").put("token","y");
        assertFalse(FilterExchange.select(src).has("token"));
        FilterExchange.apply(src,new JSONObject().put("device","z"));
        assertEquals("x",src.getString("device"));
    }
    @Test public void independentOfflineEditsAndDeletion() throws Exception {
        JSONObject from=make(), phone=make(), tv=make();
        from.getJSONObject("channels").put("old",new JSONObject());
        phone.getJSONObject("channels").put("p",new JSONObject().put("age",24));
        tv.getJSONObject("channels").put("old",new JSONObject()).put("t",new JSONObject());
        tv.put("percent",80);
        phone.put("live",true);
        JSONObject patch=FilterExchange.diff(from,phone);
        FilterExchange.apply(tv,new JSONObject(patch.toString()));
        assertEquals(80,tv.getInt("percent"));
        assertTrue(tv.getBoolean("live"));
        assertTrue(tv.getJSONObject("channels").has("t"));
        assertFalse(tv.getJSONObject("channels").has("old"));
        assertEquals(24,tv.getJSONObject("channels").getJSONObject("p").getInt("age"));
        assertEquals(0,FilterExchange.diff(tv,new JSONObject(tv.toString())).length());
    }
}
