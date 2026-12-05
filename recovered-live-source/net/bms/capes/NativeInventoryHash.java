/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.github.retrooper.packetevents.protocol.item.HashedStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.bms.capes.InventoryVisualLogic;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;

public final class NativeInventoryHash {
    private final Method asNms;
    private final Method create;
    private final Method components;
    private final Method added;
    private final Method removed;
    private final Method registryKey;
    private final Method encode;
    private final Method getOrThrow;
    private final Method asInt;
    private final Object registry;
    private final Object ops;
    private final Object generator;
    private final Map<Object, Integer> cache = new LinkedHashMap<Object, Integer>(this, 64, 0.75f, true){
        final /* synthetic */ NativeInventoryHash this$0;
        {
            NativeInventoryHash nativeInventoryHash2 = nativeInventoryHash;
            Objects.requireNonNull(nativeInventoryHash2);
            this.this$0 = nativeInventoryHash2;
            super(n, f, bl);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<Object, Integer> entry) {
            return this.size() > 2048;
        }
    };

    public NativeInventoryHash() throws ReflectiveOperationException {
        Class<?> clazz = Class.forName("net.minecraft.world.item.ItemStack");
        this.asNms = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack").getMethod("asNMSCopy", ItemStack.class);
        Object object2 = Bukkit.getServer().getClass().getMethod("getServer", new Class[0]).invoke((Object)Bukkit.getServer(), new Object[0]);
        Object object3 = object2.getClass().getMethod("registryAccess", new Class[0]).invoke(object2, new Object[0]);
        Class<?> clazz2 = Class.forName("com.mojang.serialization.DynamicOps");
        Object object4 = Class.forName("net.minecraft.util.HashOps").getField("CRC32C_INSTANCE").get(null);
        Method method2 = Class.forName("net.minecraft.resources.RegistryOps").getMethod("create", clazz2, Class.forName("net.minecraft.core.HolderLookup$Provider"));
        this.ops = method2.invoke(null, object4, object3);
        this.encode = Class.forName("net.minecraft.core.component.TypedDataComponent").getMethod("encodeValue", clazz2);
        this.getOrThrow = Class.forName("com.mojang.serialization.DataResult").getMethod("getOrThrow", new Class[0]);
        this.asInt = Class.forName("com.google.common.hash.HashCode").getMethod("asInt", new Class[0]);
        Class<?> clazz3 = Class.forName("net.minecraft.network.HashedPatchMap$HashGenerator");
        this.generator = Proxy.newProxyInstance(clazz3.getClassLoader(), new Class[]{clazz3}, (object, method, objectArray) -> {
            if (method.getName().equals("apply")) {
                return this.component(objectArray[0]);
            }
            if (method.getName().equals("toString")) {
                return "BMS inventory component hash generator";
            }
            if (method.getName().equals("hashCode")) {
                return System.identityHashCode(object);
            }
            if (method.getName().equals("equals")) {
                return object == objectArray[0];
            }
            throw new UnsupportedOperationException(method.getName());
        });
        this.create = Class.forName("net.minecraft.network.HashedStack").getMethod("create", clazz, clazz3);
        this.components = Class.forName("net.minecraft.network.HashedStack$ActualItem").getMethod("components", new Class[0]);
        Class<?> clazz4 = Class.forName("net.minecraft.network.HashedPatchMap");
        this.added = clazz4.getMethod("addedComponents", new Class[0]);
        this.removed = clazz4.getMethod("removedComponents", new Class[0]);
        this.registry = Class.forName("net.minecraft.core.registries.BuiltInRegistries").getField("DATA_COMPONENT_TYPE").get(null);
        this.registryKey = Class.forName("net.minecraft.core.Registry").getMethod("getKey", Object.class);
    }

    private synchronized int component(Object object) throws ReflectiveOperationException {
        Integer n = this.cache.get(object);
        if (n != null) {
            return n;
        }
        int n2 = (Integer)this.asInt.invoke(this.getOrThrow.invoke(this.encode.invoke(object, this.ops), new Object[0]), new Object[0]);
        this.cache.put(object, n2);
        return n2;
    }

    public InventoryVisualLogic.Fingerprint fingerprint(com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty()) {
            return null;
        }
        try {
            Object object = this.asNms.invoke(null, SpigotConversionUtil.toBukkitItemStack((com.github.retrooper.packetevents.protocol.item.ItemStack)itemStack));
            Object object2 = this.components.invoke(this.create.invoke(null, object, this.generator), new Object[0]);
            HashMap<String, Integer> hashMap = new HashMap<String, Integer>();
            HashSet<String> hashSet = new HashSet<String>();
            for (Map.Entry entry : ((Map)this.added.invoke(object2, new Object[0])).entrySet()) {
                hashMap.put(this.registryKey.invoke(this.registry, entry.getKey()).toString(), (Integer)entry.getValue());
            }
            for (Map.Entry entry : (Set)this.removed.invoke(object2, new Object[0])) {
                hashSet.add(this.registryKey.invoke(this.registry, entry).toString());
            }
            return new InventoryVisualLogic.Fingerprint(itemStack.getType().getName().toString(), hashMap, hashSet);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            throw new IllegalStateException("Cannot hash a 26.2 inventory presentation", reflectiveOperationException);
        }
    }

    public static InventoryVisualLogic.Fingerprint fingerprint(HashedStack hashedStack) {
        if (hashedStack == null) {
            return null;
        }
        HashMap<String, Integer> hashMap = new HashMap<String, Integer>();
        HashSet<String> hashSet = new HashSet<String>();
        hashedStack.getComponents().getAddedComponents().forEach((componentType, n) -> hashMap.put(componentType.getName().toString(), (Integer)n));
        hashedStack.getComponents().getRemovedComponents().forEach(componentType -> hashSet.add(componentType.getName().toString()));
        return new InventoryVisualLogic.Fingerprint(hashedStack.getItem().getName().toString(), hashMap, hashSet);
    }
}

