package ru.custommusic.client;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ru.custommusic.TechnologyProgression;

final class ResearchLabels {
    private ResearchLabels(){}
    static Component tr(String key,Object...args){return Component.translatable("progression.custommusic."+key,args);}
    static Component milestone(String id){
        var location=ResourceLocation.tryParse(id);
        if(location==null||!location.getNamespace().equals("custommusic"))return Component.literal(id);
        String key="progression.custommusic.milestone."+location.getPath();
        Component label=Component.translatable(key);
        return label.getString().equals(key)?Component.literal(location.getPath().replace('_',' ')):label;
    }
    static Component fact(TechnologyProgression.Fact fact){
        var id=ResourceLocation.tryParse(fact.subjectId());
        var item=id==null?Items.AIR:BuiltInRegistries.ITEM.get(id);
        Component name=item==Items.AIR?Component.literal(fact.subjectId()):new ItemStack(item).getHoverName();
        return switch(fact.kind()){
            case ITEM_DISCOVERED -> tr("discover",name);
            case ITEM_CRAFTED -> tr("craft",name);
            case TABLE_USED -> tr("use_table",name);
            case STATION_ASSEMBLED -> Component.translatable("station.custommusic.paired");
        };
    }
}
