# Offline JVM integration test. Requires cached dependency jars and a prior ststableRelease build.
$ErrorActionPreference = 'Stop'
$cache = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { "$HOME/.gradle" }
$api = "$PSScriptRoot/MediaServiceCore/youtubeapi"
$src = "$api/src/main/java/com/liskovsoft"
$parser = "$src/googlecommon/common/converters/jsonpath"
$out = (New-Item -Force -ItemType Directory "$PSScriptRoot/build/sponsor-json-tests").FullName
$deps = foreach ($dep in @(
    'com.jayway.jsonpath/json-path/2.4.0', 'com.google.code.gson/gson/2.8.2',
    'com.squareup.retrofit2/retrofit/2.5.0', 'com.squareup.okhttp3/okhttp/3.12.13',
    'com.squareup.okio/okio/1.15.0', 'org.slf4j/slf4j-api/1.7.25',
    'net.minidev/json-smart/2.3', 'androidx.annotation/annotation/1.1.0'
)) {
    $group, $name, $version = $dep.Split('/')
    $jar = Get-Item "$cache/caches/modules-2/files-2.1/$dep/*/$name-$version.jar" | Select-Object -First 1
    if (!$jar) { throw "Missing cached $dep" }
    $jar.FullName
}
# Reuse the real ReflectionHelper. Only Android logging and stream helpers are stubbed.
$helper = Resolve-Path "$api/build/intermediates/runtime_library_classes_jar/ststableRelease/classes.jar"
$cp = (@($out, $helper.Path) + $deps) -join [IO.Path]::PathSeparator
@'
package com.liskovsoft.sharedutils.helpers;
public class Helpers {
    public static String toString(java.io.InputStream stream) {
        try { return new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
'@ | Set-Content "$out/Helpers.java" -Encoding ascii
@'
package com.liskovsoft.sharedutils.mylogger;
public class Log {
    public static void d(String tag, String msg, Object... args) {}
    public static void e(String tag, String msg, Object... args) {}
}
'@ | Set-Content "$out/Log.java" -Encoding ascii
@'
import com.liskovsoft.googlecommon.common.converters.jsonpath.converter.JsonPathConverterFactory;
import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;
import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;
import com.liskovsoft.youtubeapi.block.data.SegmentList;
import com.liskovsoft.youtubeapi.service.data.YouTubeSponsorSegment;
import java.util.List;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SegmentClock;
import okhttp3.ResponseBody;

public class SponsorJsonTest {
    public static class Legacy {
        @JsonPath({"$.missing", "$.numbers"}) public List<Integer> numbers;
        @JsonPath("$.values") public List<Float> values;
    }
    static Legacy legacy(String json) throws Exception {
        return (Legacy) JsonPathConverterFactory.create().responseBodyConverter(Legacy.class, null, null)
            .convert(ResponseBody.create(null, json));
    }
    static int errors;
    static void check(boolean ok, String label) {
        System.out.println((ok ? "PASS " : "FAIL ") + label);
        if (!ok) errors++;
    }
    static List<SponsorSegment> parse(String json) throws Exception {
        SegmentList list = (SegmentList) JsonPathConverterFactory.create()
            .responseBodyConverter(SegmentList.class, null, null)
            .convert(ResponseBody.create(null, json));
        return YouTubeSponsorSegment.from(list);
    }
    static String skip(String times) {
        return "{\"category\":\"sponsor\",\"actionType\":\"skip\",\"segment\":" + times + "}";
    }
    public static void main(String[] args) throws Exception {
        List<SponsorSegment> result = parse("[" +
            "{\"category\":\"sponsor\",\"actionType\":\"mute\",\"segment\":[1.2346,2.3454]," +
            "\"UUID\":\"id1\",\"votes\":-3,\"locked\":1,\"videoDuration\":89.125}," +
            "{\"category\":\"chapter\",\"actionType\":\"chapter\",\"description\":\"Chapter A\",\"segment\":[3,5]}," +
            "{\"category\":\"poi_highlight\",\"actionType\":\"poi\",\"segment\":[6,6]}," +
            "{\"category\":\"sponsor\",\"actionType\":\"full\",\"segment\":[0,0],\"locked\":0}]");
        check(result != null && result.size() == 4, "four mapped segments");
        SponsorSegment s = result.get(0);
        check("mute".equals(s.getAction()) && s.getStartMs()==1235 && s.getEndMs()==2345 &&
            s.getVideoDurationMs()==89125, "mute and decimal times");
        check(SegmentClock.valid(s, 89125) && !SegmentClock.valid(s, 91000), "video duration validation");
        check(s.isLocked() && !result.get(3).isLocked() && s.getVotes()==-3 && "id1".equals(s.getUuid()), "metadata");
        check("chapter".equals(result.get(1).getAction()) && "Chapter A".equals(result.get(1).getDescription()), "chapter");
        check("poi".equals(result.get(2).getAction()) && result.get(2).getStartMs()==6000, "poi");
        check("full".equals(result.get(3).getAction()) && result.get(3).getEndMs()==0, "full");
        check(YouTubeSponsorSegment.from(SegmentList.empty()).isEmpty(), "404 empty sentinel");
        List<SponsorSegment> empty = parse("[]");
        check(empty != null && empty.isEmpty(), "HTTP 200 [] maps to empty list");
        check(parse("{}")==null, "reject object response");
        check(parse("[null,42," + skip("[1,2]") + "]").size()==1, "ignore non-object entries");
        check(legacy("{\"numbers\":[]}") == null, "legacy empty array behaviour");
        Legacy old = legacy("{\"numbers\":[12],\"values\":[1.5]}");
        check(old.numbers.get(0)==12 && old.values.get(0)==1.5f, "legacy primitive arrays and fallback paths");
        for (String times : new String[]{"[0,1,2]","[0,1,null]","[-1,10]", "[10,9]", "[0,86400000]", "[null,30]", "[\"bad\",30]", "[0]", "[]"}) {
            List<SponsorSegment> valid = parse("[" + skip(times) + "," + skip("[0,1]") + "]");
            check(valid != null && valid.size()==1 && valid.get(0).getEndMs()==1000, "discard only invalid " + times);
        }
        s = parse("[" + skip("[1.0005,2.0005]") + "]").get(0);
        check(s.getStartMs()==1001 && s.getEndMs()==2001, "half milliseconds rounded up, got " +
            s.getStartMs() + "," + s.getEndMs());
        s = parse("[" + skip("[0.5005,2.0035]") + "]").get(0);
        check(s.getStartMs()==501 && s.getEndMs()==2004, "decimal ties round upwards");
        s = parse("[" + skip("[1e-2,2e-2]") + "]").get(0);
        check(s.getStartMs()==10 && s.getEndMs()==20, "scientific notation, got " + s.getStartMs() + "," + s.getEndMs());
        if (errors>0) throw new AssertionError(errors + " failed checks");
    }
}
'@ | Set-Content "$out/SponsorJsonTest.java" -Encoding ascii
$sources = @(
    "$PSScriptRoot/common/src/main/java/com/liskovsoft/smartyoutubetv2/common/app/models/playback/controllers/SegmentClock.java",
    "$out/Helpers.java", "$out/Log.java", "$out/SponsorJsonTest.java",
    "$parser/JsonPath.java", "$parser/JsonPathObj.java", "$parser/typeadapter/JsonPathTypeAdapter.java",
    "$parser/converter/JsonPathConverterFactory.java", "$parser/converter/JsonPathRequestBodyConverter.java",
    "$parser/converter/JsonPathResponseBodyConverter.java",
    "$src/youtubeapi/block/data/Segment.java", "$src/youtubeapi/block/data/SegmentList.java",
    "$src/youtubeapi/service/data/YouTubeSponsorSegment.java",
    "$PSScriptRoot/MediaServiceCore/mediaserviceinterfaces/src/main/java/com/liskovsoft/mediaserviceinterfaces/data/SponsorSegment.java"
)
javac -cp $cp -d $out @sources
if ($LASTEXITCODE) { throw 'Sponsor JSON test compilation failed' }
java -cp $cp SponsorJsonTest
if ($LASTEXITCODE) { throw 'Sponsor JSON checks failed' }
