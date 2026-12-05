package net.bms.capes;

import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.HashedStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.Bukkit;
import java.lang.reflect.*;
import java.util.*;

/** Use the real 26.2 component codecs for the client's inventory prediction hashes.
 * PacketEvents 2.13 HashedStack.fromItemStack puts zero in added hashes and is
 * therefore NOT a real hash generator. Nothing here reads live player/world state.
 */
public final class NativeInventoryHash {
    private final Method asNms,create,components,added,removed,registryKey,encode,getOrThrow,asInt;
    private final Object registry,ops,generator;
    private final Map<Object,Integer> cache=new LinkedHashMap<>(64,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Object,Integer> e){return size()>2048;}
    };
    public NativeInventoryHash() throws ReflectiveOperationException {
        Class<?> nmsItem=Class.forName("net.minecraft.world.item.ItemStack");
        asNms=Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asNMSCopy",org.bukkit.inventory.ItemStack.class);
        Object server=Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
        Object access=server.getClass().getMethod("registryAccess").invoke(server);
        Class<?> dynamic=Class.forName("com.mojang.serialization.DynamicOps");
        Object hashOps=Class.forName("net.minecraft.util.HashOps").getField("CRC32C_INSTANCE").get(null);
        Method factory=Class.forName("net.minecraft.resources.RegistryOps").getMethod("create",dynamic,Class.forName("net.minecraft.core.HolderLookup$Provider"));
        ops=factory.invoke(null,hashOps,access);
        encode=Class.forName("net.minecraft.core.component.TypedDataComponent").getMethod("encodeValue",dynamic);
        getOrThrow=Class.forName("com.mojang.serialization.DataResult").getMethod("getOrThrow");
        asInt=Class.forName("com.google.common.hash.HashCode").getMethod("asInt");
        Class<?> hashGenerator=Class.forName("net.minecraft.network.HashedPatchMap$HashGenerator");
        generator=Proxy.newProxyInstance(hashGenerator.getClassLoader(),new Class<?>[]{hashGenerator},(p,m,args)->{
            if(m.getName().equals("apply"))return component(args[0]);
            if(m.getName().equals("toString"))return "BMS inventory component hash generator";
            if(m.getName().equals("hashCode"))return System.identityHashCode(p);
            if(m.getName().equals("equals"))return p==args[0];
            throw new UnsupportedOperationException(m.getName());
        });
        create=Class.forName("net.minecraft.network.HashedStack").getMethod("create",nmsItem,hashGenerator);
        components=Class.forName("net.minecraft.network.HashedStack$ActualItem").getMethod("components");
        Class<?> patch=Class.forName("net.minecraft.network.HashedPatchMap");
        added=patch.getMethod("addedComponents");removed=patch.getMethod("removedComponents");
        registry=Class.forName("net.minecraft.core.registries.BuiltInRegistries").getField("DATA_COMPONENT_TYPE").get(null);
        registryKey=Class.forName("net.minecraft.core.Registry").getMethod("getKey",Object.class);
    }
    private synchronized int component(Object typed) throws ReflectiveOperationException {
        Integer known=cache.get(typed);if(known!=null)return known;
        int result=(int)asInt.invoke(getOrThrow.invoke(encode.invoke(typed,ops)));
        cache.put(typed,result);return result;
    }
    public InventoryVisualLogic.Fingerprint fingerprint(ItemStack item) {
        if(item==null || item.isEmpty())return null;
        try {
            Object nms=asNms.invoke(null,SpigotConversionUtil.toBukkitItemStack(item));
            Object patch=components.invoke(create.invoke(null,nms,generator));
            Map<String,Integer> a=new HashMap<>();Set<String> r=new HashSet<>();
            for(var e:((Map<?,?>)added.invoke(patch)).entrySet())a.put(registryKey.invoke(registry,e.getKey()).toString(),(Integer)e.getValue());
            for(Object type:(Set<?>)removed.invoke(patch))r.add(registryKey.invoke(registry,type).toString());
            return new InventoryVisualLogic.Fingerprint(item.getType().getName().toString(),a,r);
        }catch(ReflectiveOperationException ex){throw new IllegalStateException("Cannot hash a 26.2 inventory presentation",ex);}
    }
    public static InventoryVisualLogic.Fingerprint fingerprint(HashedStack item) {
        if(item==null)return null;
        Map<String,Integer> a=new HashMap<>();Set<String> r=new HashSet<>();
        item.getComponents().getAddedComponents().forEach((key,value)->a.put(key.getName().toString(),value));
        item.getComponents().getRemovedComponents().forEach(key->r.add(key.getName().toString()));
        return new InventoryVisualLogic.Fingerprint(item.getItem().getName().toString(),a,r);
    }
}
