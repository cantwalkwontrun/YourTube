# Run after compiling the ststableRelease variant.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$common='common/src/main/java/com/liskovsoft/smartyoutubetv2/common'
$d='smarttubetv/src/main/java/com/liskovsoft/smartyoutubetv2/tv/ui/playback'
$tests=$d.Replace('/main/','/test/')
$api='MediaServiceCore/youtubeapi'
$out=New-Item -ItemType Directory -Force smarttubetv/build/precision-tests
$cache="$HOME/.gradle/caches/modules-2/files-2.1"
$cp=(Get-ChildItem "$cache/junit/junit/4.13.2/*/*.jar","$cache/org.hamcrest/hamcrest-core/*/*/*.jar","$cache/org.json/json/*/*/*.jar").FullName -join ';'
$cp+=";$api/build/intermediates/javac/ststableRelease/classes;MediaServiceCore/mediaserviceinterfaces/build/intermediates/javac/release/classes;SharedModules/sharedutils/build/intermediates/javac/release/classes;$env:LOCALAPPDATA/Android/Sdk/platforms/android-34/android.jar"
$ctest=$common.Replace('/main/','/test/')
$cp+=";common/build/intermediates/javac/ststableRelease/classes;smarttubetv/build/intermediates/javac/ststableRelease/classes;"
$cp+=(Get-ChildItem "$cache/io.reactivex.rxjava2/rxjava/*/*/*.jar","$cache/org.reactivestreams/reactive-streams/*/*/*.jar").FullName -join ';'
javac -encoding UTF-8 -cp "$cp" -d $out "$common/misc/BackupStore.java" "$common/misc/ZipHelper.java" "$common/utils/LocalPassword.java" "$($common.Replace('/main/','/test/'))/misc/BackupStoreChecks.java" "$d/CinemaPolicy.java" "$d/SponsorDraft.java" "$common/app/models/playback/controllers/SegmentClock.java" "$tests/SponsorDraftTest.java" "$tests/SponsorDraftExtraTest.java" "$ctest/app/models/playback/controllers/SegmentClockExtraTest.java" "$tests/../browse/HomeLayoutPolicyTest.java" "$ctest/app/presenters/HomePageRequestsTest.java" "$ctest/misc/BrowseRequestsChecks.java" "$ctest/proxy/ProxyCredentialsChecks.java" "$ctest/proxy/PasswdURITest.java" "$tests/PlaybackPolicyTest.java" "$tests/CinemaControlsExtraTest.java" "$api/src/test/java/com/liskovsoft/youtubeapi/lounge/ReceiverRegressionTest.java"
if($LASTEXITCODE){throw 'Compilation failed'}
java -ea -cp "$out;$cp" com.liskovsoft.smartyoutubetv2.common.misc.BackupStoreChecks
if($LASTEXITCODE){throw 'Backup regression'}
java -ea -cp "$out;$cp" com.liskovsoft.smartyoutubetv2.common.misc.BrowseRequestsChecks
if($LASTEXITCODE){throw 'Feed request regression'}
java -ea -cp "$out;$cp" com.liskovsoft.smartyoutubetv2.common.proxy.ProxyCredentialsChecks
if($LASTEXITCODE){throw 'Credential scope regression'}
java -ea -cp "$out;$cp" org.junit.runner.JUnitCore com.liskovsoft.smartyoutubetv2.common.proxy.PasswdURITest com.liskovsoft.smartyoutubetv2.tv.ui.playback.CinemaControlsExtraTest com.liskovsoft.smartyoutubetv2.tv.ui.browse.HomeLayoutPolicyTest com.liskovsoft.smartyoutubetv2.common.app.presenters.HomePageRequestsTest com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SegmentClockExtraTest com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorDraftExtraTest com.liskovsoft.smartyoutubetv2.tv.ui.playback.PlaybackPolicyTest com.liskovsoft.smartyoutubetv2.tv.ui.playback.SponsorDraftTest com.liskovsoft.youtubeapi.lounge.ReceiverRegressionTest
if($LASTEXITCODE){throw 'Precision regression'}
