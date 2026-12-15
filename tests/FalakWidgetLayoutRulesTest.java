package com.kalender.falak;
public final class FalakWidgetLayoutRulesTest {
    private static int checks;
    private static void check(boolean b, String m) { checks++; if (!b) throw new AssertionError(m); }
    public static void main(String[] args) {
        check(FalakWidgetLayoutRules.width(150,310,false)==150,"portrait width");
        check(FalakWidgetLayoutRules.height(64,160,false)==160,"portrait height");
        check(FalakWidgetLayoutRules.width(150,310,true)==310,"landscape width");
        check(FalakWidgetLayoutRules.height(64,160,true)==64,"landscape height");
        check(FalakWidgetLayoutRules.vertical("compact","auto",150,110),"compact narrow");
        check(!FalakWidgetLayoutRules.vertical("compact","auto",300,70),"compact wide");
        check(FalakWidgetLayoutRules.vertical("center","auto",300,150),"center default");
        check(FalakWidgetLayoutRules.vertical("full","horizontal",180,120),"safe fallback");
        check(FalakWidgetLayoutRules.vertical("full","vertical",350,160),"manual vertical");
        for (String mode : new String[]{"center","compact","full"}) for (int w : new int[]{110,140,180,230,300,420}) for (int h : new int[]{40,64,100,160,240}) for(float ratio : new float[]{1f,1.3f,2f}) {
            boolean vertical=FalakWidgetLayoutRules.vertical(mode,"auto",w,h);
            float size=FalakWidgetLayoutRules.clock(mode,vertical,w,h,1.14f,ratio);
            check(Float.isFinite(size)&&size>=6f&&size<=55f,"font bounds");
            check(FalakWidgetLayoutRules.clock(mode,vertical,w,h,1.14f,2f)<=FalakWidgetLayoutRules.clock(mode,vertical,w,h,1.14f,1f),"font scale cap");
        }
        check(FalakWidgetLayoutRules.horizontalPadding("full",330)==12,"restore full padding");
        check(FalakWidgetLayoutRules.horizontalPadding("compact",300)==14,"restore compact padding");
        check(FalakWidgetLayoutRules.verticalPadding("center",150)==10,"restore center padding");
        check(FalakWidgetLayoutRules.contentWidth("full",330)==306,"no gear gutter");
        check(!FalakWidgetLayoutRules.vertical("full","auto",270,210),"wide full stays horizontal");
        check(FalakWidgetLayoutRules.clock("full",false,300,220,1f,1f)==34f,"normal full clock size");
        check(FalakWidgetLayoutRules.clock("center",true,300,200,1f,1f)==48f,"normal center clock size");
        check(FalakWidgetLayoutRules.dateScale("full",false,300,1f,1f)==1f,"normal full text size");
        check(FalakWidgetLayoutRules.horizontalPadding("compact",110)==6,"small widget symmetric padding");
        check(!FalakWidgetLayoutRules.showDates(40,true),"short date fallback");
        check(!FalakWidgetLayoutRules.showPrayerRow(80,true),"short prayer row");
        check(FalakWidgetLayoutRules.agendaRows(80,true,true,true)==0,"no agenda overflow");
        check(FalakWidgetLayoutRules.agendaRows(300,false,false,false)==5,"max agenda rows");
        System.out.println("Widget layout: "+checks+" checks passed");
    }
}
