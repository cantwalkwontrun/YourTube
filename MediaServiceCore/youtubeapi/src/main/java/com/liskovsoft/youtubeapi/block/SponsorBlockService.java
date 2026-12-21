package com.liskovsoft.youtubeapi.block;

import android.content.Context;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.block.data.SegmentList;
import com.liskovsoft.googlecommon.common.helpers.ServiceHelper;
import com.liskovsoft.googlecommon.common.converters.jsonpath.converter.JsonPathConverterFactory;
import java.net.URI;
import java.util.Set;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.Response;
import retrofit2.Call;

public class SponsorBlockService {
    public static final String MAIN="https://sponsor.ajay.app", ALT="https://api.sponsor.ajay.app", BETA=MAIN+"/test";
    private static final String FILE="sponsor_read_service";
    private static class Holder { static final SponsorBlockService INSTANCE=new SponsorBlockService(); }
    // No app interceptors, credentials, cookies, retries or redirects to other services.
    private final SponsorBlockApi api=new Retrofit.Builder().baseUrl(MAIN+"/")
            .client(new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                    .retryOnConnectionFailure(false).build())
            .addConverterFactory(JsonPathConverterFactory.create()).build().create(SponsorBlockApi.class);
    private SponsorBlockService() {}
    public static SponsorBlockService instance(){return Holder.INSTANCE;}

    public static String origin(String input){
        if(input==null || input.length()>255)return null;
        try{
            URI u=new URI(input.trim());
            if(!"https".equalsIgnoreCase(u.getScheme()) || u.getHost()==null ||
                u.getRawUserInfo()!=null || u.getRawQuery()!=null || u.getRawFragment()!=null ||
                u.getPort()==0 || u.getPort()>65535 ||
                (!u.getRawPath().isEmpty() && !"/".equals(u.getRawPath())))return null;
            return "https://"+u.getHost().toLowerCase(java.util.Locale.ROOT)+
                (u.getPort()<0 || u.getPort()==443?"":":"+u.getPort());
        }catch(Exception malformed){return null;}
    }
    public static String base(Context context){
        String value=context==null?null:context.getSharedPreferences(FILE,0).getString("origin",null);
        if(BETA.equals(value))return BETA;
        if(value!=null && value.equals(origin(value)))return value;
        return GlobalPreferences.isInitialized() && GlobalPreferences.sInstance.isContentBlockAltServerEnabled()?ALT:MAIN;
    }
    public static void select(Context context,String origin){
        if(!BETA.equals(origin) && (origin==null || !origin.equals(origin(origin))))throw new IllegalArgumentException();
        GlobalPreferences.instance(context).setContentBlockAltServerEnabled(ALT.equals(origin));
        context.getSharedPreferences(FILE,0).edit().putString("origin",MAIN.equals(origin)||ALT.equals(origin)?null:origin).apply();
    }
    public SegmentList getSegmentList(String videoId){return getSegmentList(videoId,null);}
    public SegmentList getSegmentList(String videoId,Set<String> categories){
        String url=base(GlobalPreferences.context())+"/api/skipSegments";
        Call<SegmentList> call=categories==null || categories.isEmpty()?api.read(url,videoId,null):
            api.read(url+SponsorBlockApi.ACTIONS,videoId,ServiceHelper.toJsonArrayString(categories));
        try{
            Response<SegmentList> response=call.execute();
            if(response.errorBody()!=null)response.errorBody().close();
            return response.code()==404?SegmentList.empty():response.body();
        }catch(java.io.IOException | RuntimeException failure){return null;}
    }
}
