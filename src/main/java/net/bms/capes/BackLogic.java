package net.bms.capes;

/** Priority and native cape-bit rules; no Bukkit/packet state. */
public final class BackLogic {
    private BackLogic() {}
    public enum NativeMode { AUTO, ON, OFF;
        public NativeMode next(){return values()[(ordinal()+1)%values().length];}
        public static NativeMode parse(String text){try{return valueOf(text.toUpperCase(java.util.Locale.ROOT));}catch(RuntimeException ex){return AUTO;}}
    }
    public enum Kind { NONE, ARMOR, COSMETIC }
    public record Preferences(boolean armor,boolean cosmetic,NativeMode minecraft) {}
    public static java.util.List<Integer> appendPassenger(java.util.List<Integer> existing,int display) {
        if(existing.contains(display))return java.util.List.copyOf(existing);
        var result=new java.util.ArrayList<>(existing);result.add(display);return java.util.List.copyOf(result);
    }
    public static Kind choose(boolean hasArmor,boolean hasCosmetic,Preferences settings) {
        if(hasCosmetic && settings.cosmetic)return Kind.COSMETIC;
        if(hasArmor && settings.armor)return Kind.ARMOR;
        return Kind.NONE;
    }
    public static byte skinParts(int original,NativeMode preference,boolean actualCustomDisplay) {
        int result=original&0xff;
        if(actualCustomDisplay || preference==NativeMode.OFF)result&=~1;
        else if(preference==NativeMode.ON)result|=1;
        return (byte)result;
    }
    public static CapeLogic.Motion attached(boolean crouch,float height,float crouchHeight,float back) {
        return new CapeLogic.Motion(crouch?28.64789f:0,0,crouch?crouchHeight:height,back+(crouch?.04f:0));
    }
}
