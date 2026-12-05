package net.bms.capes;
public final class BackLogicTest {
    static int checks;
    static void check(boolean value){checks++;if(!value)throw new AssertionError("Back check "+checks);}
    public static void main(String[]args){
        for(int raw=0;raw<256;raw++)for(var mode:BackLogic.NativeMode.values())for(boolean custom:new boolean[]{false,true}){
            int result=BackLogic.skinParts(raw,mode,custom)&0xff;
            check((result&0xfe)==(raw&0xfe)); // No jacket/hat/sleeve/etc changes.
            boolean expected=!custom && mode!=BackLogic.NativeMode.OFF && (mode==BackLogic.NativeMode.ON || (raw&1)!=0);
            check(((result&1)!=0)==expected);
        }
        for(boolean hasArmor:new boolean[]{false,true})for(boolean hasCosmetic:new boolean[]{false,true})
            for(boolean armor:new boolean[]{false,true})for(boolean cosmetic:new boolean[]{false,true}){
                var p=new BackLogic.Preferences(armor,cosmetic,BackLogic.NativeMode.AUTO);
                var actual=BackLogic.choose(hasArmor,hasCosmetic,p);
                var wanted=hasCosmetic&&cosmetic?BackLogic.Kind.COSMETIC:hasArmor&&armor?BackLogic.Kind.ARMOR:BackLogic.Kind.NONE;
                check(actual==wanted);
            }
        var fixed=BackLogic.attached(false,1.4f,1.15f,.14f);
        check(fixed.swing()==0 && fixed.side()==0 && fixed.neckHeight()==1.4f && fixed.backOffset()==.14f);
        var crouch=BackLogic.attached(true,1.4f,1.15f,.14f);
        check(crouch.side()==0 && crouch.neckHeight()==1.15f && Math.abs(crouch.swing()-28.64789f)<.0001);
        check(BackLogic.NativeMode.parse("off")==BackLogic.NativeMode.OFF);
        check(BackLogic.NativeMode.parse("invalid")==BackLogic.NativeMode.AUTO);
        check(BackLogic.NativeMode.OFF.next()==BackLogic.NativeMode.AUTO);
        check(BackLogic.appendPassenger(java.util.List.of(),100).equals(java.util.List.of(100)));
        check(BackLogic.appendPassenger(java.util.List.of(3,5),100).equals(java.util.List.of(3,5,100)));
        check(BackLogic.appendPassenger(java.util.List.of(3,100,5),100).equals(java.util.List.of(3,100,5)));
        check(java.util.List.of(3,5).equals(BackLogic.appendPassenger(java.util.List.of(3,5),100).subList(0,2)));
        System.out.println("BackLogicTest: "+checks+" checks passed");
    }
}
