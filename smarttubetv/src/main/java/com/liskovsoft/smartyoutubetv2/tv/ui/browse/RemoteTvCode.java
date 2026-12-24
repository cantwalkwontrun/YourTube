package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Locale;

/** Direct local routing, including across subnets where multicast discovery cannot reach the TV. */
final class RemoteTvCode {
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final int BLOCK=1<<24;
    private RemoteTvCode(){}

    // The last six digits are fresh for every invitation. Only the route is predictable.
    static String create(String ip)throws IOException{
        if(!NearbyPair.local(ip))throw new IOException("No TV address");
        String[] parts=ip.split("\\.");
        int suffix=Integer.parseInt(parts[2])*256+Integer.parseInt(parts[3]);
        if(ip.startsWith("192.168."))return String.format(Locale.US,"%05d%06d",suffix,RANDOM.nextInt(1000000));
        int group=ip.startsWith("10.")?1:ip.startsWith("172.")?2:3;
        int route=group*BLOCK+Integer.parseInt(parts[1])*65536+suffix;
        return String.format(Locale.US,"%08d%06d",route,RANDOM.nextInt(1000000));
    }

    static String normalize(String input){
        StringBuilder number=new StringBuilder(14);
        for(int i=0;i<input.length();i++){
            char c=input.charAt(i);
            if(c=='-' || Character.isSpaceChar(c))continue;
            int digit=Character.digit(c,10);
            if(digit<0 || number.length()>=14)return "";
            number.append(digit);
        }
        return number.toString();
    }

    static String address(String digits){
        if(digits==null || !digits.matches("[0-9]{11}|[0-9]{14}"))return null;
        int route=Integer.parseInt(digits.substring(0,digits.length()-6));
        int block=route/BLOCK;
        String prefix;
        if(digits.length()==11 && route<65536)prefix="192.168.";
        else if(digits.length()==14 && block>=1 && block<=3)
            prefix=(block==1?"10.":block==2?"172.":"100.")+((route>>16)&255)+".";
        else return null;
        String ip=prefix+((route>>8)&255)+"."+(route&255);
        return NearbyPair.local(ip)?ip:null;
    }

    static String display(String digits){
        int end=digits.length()-6;
        String route=end==5?digits.substring(0,end):digits.substring(0,4)+" "+digits.substring(4,end);
        return route+" "+digits.substring(end,end+3)+" "+digits.substring(end+3);
    }
}
