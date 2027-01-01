package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Rules for playable Home cards. Never classify by a creator's video title. */
final class HomeFilters {
    enum Rule {
        MIXES("mixes","Hide mixes","Hide YouTube mixes and radio playlists."),
        MEMBERS("members","Hide members-only videos","Hide videos labelled for channel members. Regular uploads from the same channel stay visible."),
        PAID("paid","Hide paid videos","Hide rent, buy and pay-to-watch cards. Films and TV use Films to show. Paid promotion disclosures are unaffected."),
        FEATURED("featured","Hide YouTube featured content","Hide featured and promotional cards and shelves labelled by YouTube."),
        PODCASTS("podcasts","Hide podcasts","Hide labelled podcasts and podcast shelves."),
        PLAYLISTS("playlists","Hide playlists","Hide playlist cards on Home. Mixes have a separate switch."),
        REPLAYS("replays","Hide previous live streams","Hide completed broadcasts labelled as streamed. Live streams have their own switch."),
        COLLABS("collabs","Hide collaborations","Hide videos explicitly labelled as collaborations."),
        DUBBED("dubbed","Hide auto-dubbed videos","Hide videos labelled as automatically dubbed."),
        AI("ai","Hide AI-labelled videos","Hide videos with an AI or synthetic content disclosure from YouTube.");

        final String key,title,help;
        Rule(String key,String title,String help) {
            this.key=key;
            this.title=title;
            this.help=help;
        }
    }
    static final String[] FILMS={"All films","Free films only","Paid films only","Hide all films"};
    static final String[] VIEWS={"Off","100","500","1,000","5,000","10,000","50,000","100,000"};
    private static final int[] COUNTS={0,100,500,1000,5000,10000,50000,100000};
    private static final Pattern VIEWS_TEXT=Pattern.compile("^(no|[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+(?:\\.[0-9]+)?)([kmb]?) views?(?: +(.+))?$");
    private static final Pattern BIDI=Pattern.compile("[\\u061c\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]");
    private static final Pattern PRICE=Pattern.compile("^(?:rent|buy|rent or buy|buy or rent|from)(?: from)? [£€$][0-9].*$");
    private static final Pattern SPLIT=Pattern.compile("[•·\\n]");
    private final java.util.EnumSet<Rule> hidden=java.util.EnumSet.noneOf(Rule.class);
    int films,views;

    boolean hides(Rule rule) { return hidden.contains(rule); }
    void set(Rule rule,boolean enabled) {
        if (enabled) hidden.add(rule); else hidden.remove(rule);
    }
    void read(JSONObject data) {
        for (Rule r:Rule.values()) set(r,data.optBoolean(r.key,false));
        films=index(data,"films",FILMS.length);
        views=index(data,"views",VIEWS.length);
    }
    private static int index(JSONObject data,String key,int size) {
        int i=data.optInt(key,0);
        return i>=0 && i<size ? i : 0;
    }
    JSONObject write(JSONObject data) throws JSONException {
        for (Rule r:Rule.values()) data.put(r.key,hides(r));
        return data.put("films",films).put("views",views);
    }

    private static String clean(String value) {
        return value==null ? "" : BIDI.matcher(value).replaceAll("").replace('\u00a0',' ').trim().toLowerCase(Locale.ROOT);
    }
    boolean accepts(String labels,String badge,String shelf,String author,CharSequence subtitle,
                    String playlist,boolean collection,boolean movie,boolean replay) {
        if (hidden.isEmpty() && films==0 && views==0) return true;
        String group=clean(shelf), owner=clean(author);
        boolean mix=playlist!=null && playlist.startsWith("RD");
        boolean film=movie || owner.equals("youtube movies") || owner.equals("youtube movies & tv")
                || owner.equals("youtube films") || owner.equals("youtube films & tv");
        boolean paid=false,free=false;
        if (hides(Rule.REPLAYS) && replay) return false;
        if (hides(Rule.FEATURED) && (group.equals("featured") || group.equals("featured on youtube")
                || group.equals("youtube featured") || group.equals("featured by youtube") || group.equals("from youtube"))) return false;
        if (hides(Rule.PODCASTS) && (group.equals("podcasts") || group.equals("popular podcasts"))) return false;
        // A channel name can itself contain separators and badge words (e.g. Studio • Podcast).
        String details=clean(subtitle==null ? "" : subtitle.toString());
        if (!owner.isEmpty() && details.startsWith(owner)) {
            int boundary=owner.length();
            while (boundary<details.length() && details.charAt(boundary)==' ') boundary++;
            if (boundary==details.length() || SPLIT.matcher(details).region(boundary,details.length()).lookingAt())
                details=details.substring(boundary);
        }
        for (String raw:SPLIT.split(clean(labels)+"•"+clean(badge)+"•"+details)) {
            String s=raw.trim();
            if (s.isEmpty() || s.equals(owner)) continue;
            switch (s) {
                case "mix": case "youtube mix": case "radio": mix=true; break;
                case "playlist": collection=true; break;
                case "members only": case "members-only": case "members only video": case "members first":
                    if (hides(Rule.MEMBERS)) return false;
                    break;
                case "rent": case "buy": case "rent or buy": case "buy or rent": case "pay to watch": case "paid":
                    paid=true; break;
                case "free with ads": case "free to watch": free=true; break;
                case "film": case "movie": case "tv show": case "youtube films": case "youtube movies":
                case "youtube movies & tv": case "youtube films & tv": film=true; break;
                case "featured": case "featured on youtube": case "youtube featured": case "featured by youtube":
                case "youtube promotion": case "promoted":
                    if (hides(Rule.FEATURED)) return false;
                    break;
                case "podcast": case "podcast episode":
                    if (hides(Rule.PODCASTS)) return false;
                    break;
                case "collaboration": case "collab":
                    if (hides(Rule.COLLABS)) return false;
                    break;
                case "auto-dubbed": case "auto dubbed":
                    if (hides(Rule.DUBBED)) return false;
                    break;
                case "ai-generated": case "altered or synthetic content": case "made with ai":
                    if (hides(Rule.AI)) return false;
                    break;
                default:
                    if (hides(Rule.REPLAYS) && s.startsWith("streamed ") && s.endsWith(" ago")) return false;
                    if (PRICE.matcher(s).matches()) paid=true;
                    if ((views>0 || hides(Rule.REPLAYS)) && hideViewLine(s)) return false;
            }
        }
        if (mix ? hides(Rule.MIXES) : collection && hides(Rule.PLAYLISTS)) return false;
        if (!film) return !paid || !hides(Rule.PAID);
        if (films==3) return false;
        if (paid==free) return true;
        return !(films==1 && paid || films==2 && free);
    }
    private boolean hideViewLine(String value) {
        Matcher match=VIEWS_TEXT.matcher(value);
        if (!match.matches()) return false;
        // A tile can place the broadcast date on the same line as the view count.
        String date=match.group(3);
        if (date!=null && FeedFilter.ageText(date)==null) return false;
        if (hides(Rule.REPLAYS) && date!=null && date.startsWith("streamed ") && date.endsWith(" ago")) return true;
        if (views==0) return false;
        if ("no".equals(match.group(1))) return true;
        String suffix=match.group(2);
        double scale="k".equals(suffix)?1000 : "m".equals(suffix)?1000000 : "b".equals(suffix)?1000000000 : 1;
        return Double.parseDouble(match.group(1).replace(",",""))*scale<COUNTS[views];
    }
}
