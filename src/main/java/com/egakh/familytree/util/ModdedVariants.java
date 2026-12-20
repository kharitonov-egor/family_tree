package com.egakh.familytree.util;

import com.egakh.familytree.FamilyTreeMod;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Variants of animals from mods that keep them outside Minecraft's variant system. Mods name these methods
 * themselves, so the names survive every loader's remapping and reflection finds them without a dependency.
 * Naturalist and Wilder Wild expose {@code getVariantLocation()}, Critters and Companions a {@code VariantBehaviour},
 * and Alex's Mobs and Friends&Foes a plain {@code getVariant()}.
 */
final class ModdedVariants {
    static final int MAX_LENGTH = 64;
    private static final ClassValue<List<Access>> ACCESS = new ClassValue<>() {
        @Override
        protected List<Access> computeValue(Class<?> type) {
            return discover(type);
        }
    };
    private static final ClassValue<Optional<Method>> NAME = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            Method method = method(type, "getName");
            return method != null && method.getReturnType() == String.class ? Optional.of(method) : Optional.empty();
        }
    };
    private static final Set<Class<?>> REPORTED = ConcurrentHashMap.newKeySet();

    private ModdedVariants() {}

    static String read(Object animal) {
        for (Access access : ACCESS.get(animal.getClass())) {
            try {
                String variant = access.read(animal);
                if (variant != null) return variant;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                report(animal, failure);
            }
        }
        return null;
    }

    /** Returns false when the animal can't take the variant, which leaves it as it was. */
    static boolean apply(Object animal, String variant, HolderLookup.Provider registries) {
        for (Access access : ACCESS.get(animal.getClass())) {
            try {
                if (access.read(animal) == null) continue;
                return access.apply(animal, variant, registries);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                report(animal, failure);
            }
        }
        return false;
    }

    private interface Access {
        String read(Object animal) throws ReflectiveOperationException;

        boolean apply(Object animal, String variant, HolderLookup.Provider registries) throws ReflectiveOperationException;
    }

    private static List<Access> discover(Class<?> type) {
        List<Access> found = new ArrayList<>();
        try {
            Method location = method(type, "getVariantLocation");
            if (location != null) found.add(new Located(location, method(type, "setVariantString", String.class),
                    method(type, "setVariant", location.getReturnType()), method(type, "getVariantRegistryKey"),
                    method(type, "getVariantAsHolder")));
            Method behaviours = method(type, "getBehaviours");
            if (behaviours != null) {
                Access behaviour = behaviour(behaviours);
                if (behaviour != null) found.add(behaviour);
            }
            Method getter = method(type, "getVariant");
            if (getter != null) found.add(new Plain(type, getter));
        } catch (RuntimeException | LinkageError failure) {
            report(type, failure);
        }
        return List.copyOf(found);
    }

    /** Critters and Companions keeps the variant in a behaviour object that only some of its animals have. */
    private static Access behaviour(Method behaviours) {
        Class<?> container = behaviours.getReturnType();
        Method optional = method(container, "optional", Class.class);
        if (optional == null || optional.getReturnType() != Optional.class) return null;
        try {
            Class<?> variant = Class.forName(container.getPackageName() + ".VariantBehaviour", false, container.getClassLoader());
            Method getter = method(variant, "getVariant"), setter = method(variant, "setVariant", int.class);
            return getter == null || setter == null ? null : new Behaviour(behaviours, optional, variant, getter, setter);
        } catch (ClassNotFoundException missing) {
            return null;
        }
    }

    private record Located(Method getter, Method textSetter, Method idSetter, Method registryKey, Method holder) implements Access {
        @Override
        public String read(Object animal) throws ReflectiveOperationException {
            Object id = getter.invoke(animal);
            return id == null ? null : bounded(id.toString());
        }

        @Override
        public boolean apply(Object animal, String variant, HolderLookup.Provider registries) throws ReflectiveOperationException {
            Identifier id = Identifier.tryParse(variant);
            if (id == null || !registered(animal, id, registries)) return false;
            if (textSetter != null) textSetter.invoke(animal, id.toString());
            else if (idSetter != null) idSetter.invoke(animal, id);
            else return false;
            return id.toString().equals(read(animal));
        }

        private boolean registered(Object animal, Identifier id, HolderLookup.Provider registries) throws ReflectiveOperationException {
            if (registryKey != null && registryKey.invoke(animal) instanceof ResourceKey<?> key)
                return EntityVariants.registered(key.identifier(), id, registries);
            if (holder != null && holder.invoke(animal) instanceof Holder<?> current) {
                ResourceKey<?> key = current.unwrapKey().orElse(null);
                return key != null && EntityVariants.registered(key.registry(), id, registries);
            }
            return true;
        }
    }

    private record Behaviour(Method behaviours, Method optional, Class<?> type, Method getter, Method setter) implements Access {
        @Override
        public String read(Object animal) throws ReflectiveOperationException {
            Object behaviour = behaviour(animal);
            return behaviour == null ? null : number(getter.invoke(behaviour));
        }

        @Override
        public boolean apply(Object animal, String variant, HolderLookup.Provider registries) throws ReflectiveOperationException {
            Integer number = VariantRules.number(variant);
            Object behaviour = behaviour(animal);
            if (number == null || behaviour == null) return false;
            Object before = getter.invoke(behaviour);
            setter.invoke(behaviour, number);
            if (variant.equals(number(getter.invoke(behaviour)))) return true;
            setter.invoke(behaviour, before);
            return false;
        }

        private Object behaviour(Object animal) throws ReflectiveOperationException {
            Object container = behaviours.invoke(animal);
            return container == null ? null : ((Optional<?>) optional.invoke(container, type)).orElse(null);
        }
    }

    private record Plain(Class<?> type, Method getter) implements Access {
        @Override
        public String read(Object animal) throws ReflectiveOperationException {
            return text(getter.invoke(animal));
        }

        @Override
        public boolean apply(Object animal, String variant, HolderLookup.Provider registries) throws ReflectiveOperationException {
            Object before = getter.invoke(animal);
            Object parsed = before instanceof Number ? VariantRules.number(variant)
                    : before instanceof String ? variant : EntityVariants.parse(before, variant, registries);
            if (parsed == null) return false;
            Method setter = setter(parsed);
            if (setter == null) return false;
            setter.invoke(animal, parsed);
            if (variant.equals(read(animal))) return true;
            setter.invoke(animal, before);
            return false;
        }

        private Method setter(Object value) {
            for (Method method : type.getMethods()) {
                if (!method.getName().equals("setVariant") || method.getParameterCount() != 1 || Modifier.isStatic(method.getModifiers())) continue;
                Class<?> parameter = method.getParameterTypes()[0];
                boolean fits = parameter == int.class ? value instanceof Integer : parameter.isInstance(value);
                if (fits && method.trySetAccessible()) return method;
            }
            return null;
        }
    }

    private static String text(Object value) throws ReflectiveOperationException {
        if (value == null) return null;
        if (value instanceof Number) return number(value);
        if (value instanceof String text) return bounded(text);
        if (value instanceof Identifier id) return bounded(id.toString());
        String known = EntityVariants.format(value);
        if (known != null) return bounded(known);
        Method name = NAME.get(value.getClass()).orElse(null);
        return name == null ? null : bounded((String) name.invoke(value));
    }

    private static String number(Object value) {
        if (!(value instanceof Integer || value instanceof Short || value instanceof Byte)) return null;
        int number = ((Number) value).intValue();
        return number < 0 ? null : Integer.toString(number);
    }

    private static String bounded(String variant) {
        return variant == null || variant.isBlank() || variant.length() > MAX_LENGTH ? null : variant;
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) {
        try {
            Method method = type.getMethod(name, parameters);
            return Modifier.isStatic(method.getModifiers()) || !method.trySetAccessible() ? null : method;
        } catch (NoSuchMethodException missing) {
            return null;
        }
    }

    private static void report(Object animal, Throwable failure) {
        Class<?> type = animal instanceof Class<?> named ? named : animal.getClass();
        Throwable cause = failure instanceof InvocationTargetException wrapped && wrapped.getCause() != null ? wrapped.getCause() : failure;
        if (REPORTED.add(type)) FamilyTreeMod.LOGGER.warn("Family Tree can't read the variant of {}", type.getName(), cause);
    }
}
