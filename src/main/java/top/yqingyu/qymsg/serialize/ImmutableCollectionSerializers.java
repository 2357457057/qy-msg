package top.yqingyu.qymsg.serialize;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.Serializer;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;

import java.util.*;
import java.util.function.Function;

/**
 * Kryo 不可变集合与定长集合自定义序列化器（零第三方依赖、零反射，兼容 JDK 17+）。
 * <p>
 * 解决 Kryo 默认 {@code CollectionSerializer} / {@code MapSerializer} 在反序列化时调用
 * {@code add()} / {@code put()} 导致 {@link UnsupportedOperationException} 的问题。
 */
public final class ImmutableCollectionSerializers {

    private ImmutableCollectionSerializers() {
    }

    /**
     * 向 Kryo 注册所有不可变集合与定长集合的默认序列化器。
     * <p>
     * 使用 {@link Kryo#addDefaultSerializer(Class, Serializer)} 而非 {@code register}，
     * 不改变已有类的注册 ID，且注册顺序遵循「子类优先于父类」。
     */
    public static void registerSerializers(Kryo kryo) {
        // 1. Collections.unmodifiable*（按子类 -> 父类顺序注册）
        kryo.addDefaultSerializer(
                Collections.unmodifiableNavigableSet(new TreeSet<>()).getClass(),
                new UnmodifiableCollectionSerializer<>(TreeSet::new, Collections::unmodifiableNavigableSet));
        kryo.addDefaultSerializer(
                Collections.unmodifiableSortedSet(new TreeSet<>()).getClass(),
                new UnmodifiableCollectionSerializer<>(TreeSet::new, Collections::unmodifiableSortedSet));
        kryo.addDefaultSerializer(
                Collections.unmodifiableSet(Collections.emptySet()).getClass(),
                new UnmodifiableCollectionSerializer<>(LinkedHashSet::new, Collections::unmodifiableSet));
        kryo.addDefaultSerializer(
                Collections.unmodifiableList(new ArrayList<>()).getClass(),
                new UnmodifiableCollectionSerializer<>(ArrayList::new, Collections::unmodifiableList));
        kryo.addDefaultSerializer(
                Collections.unmodifiableList(new LinkedList<>()).getClass(),
                new UnmodifiableCollectionSerializer<>(ArrayList::new, Collections::unmodifiableList));
        kryo.addDefaultSerializer(
                Collections.unmodifiableCollection(Collections.emptyList()).getClass(),
                new UnmodifiableCollectionSerializer<>(ArrayList::new, Collections::unmodifiableCollection));

        kryo.addDefaultSerializer(
                Collections.unmodifiableNavigableMap(new TreeMap<>()).getClass(),
                new UnmodifiableMapSerializer<>(TreeMap::new, Collections::unmodifiableNavigableMap));
        kryo.addDefaultSerializer(
                Collections.unmodifiableSortedMap(new TreeMap<>()).getClass(),
                new UnmodifiableMapSerializer<>(TreeMap::new, Collections::unmodifiableSortedMap));
        kryo.addDefaultSerializer(
                Collections.unmodifiableMap(Collections.emptyMap()).getClass(),
                new UnmodifiableMapSerializer<>(LinkedHashMap::new, Collections::unmodifiableMap));

        // 2. Java 9+ ImmutableCollections (List.of / Set.of / Map.of / copyOf / subList)
        UnmodifiableCollectionSerializer<List<Object>, ArrayList<Object>> jdkImmutableListSerializer =
                new UnmodifiableCollectionSerializer<>(ArrayList::new, List::copyOf);
        kryo.addDefaultSerializer(List.of().getClass(), jdkImmutableListSerializer);
        kryo.addDefaultSerializer(List.of(1).getClass(), jdkImmutableListSerializer);
        kryo.addDefaultSerializer(List.of(1, 2, 3).getClass(), jdkImmutableListSerializer);
        kryo.addDefaultSerializer(List.of(1, 2, 3).subList(0, 2).getClass(), jdkImmutableListSerializer);

        UnmodifiableCollectionSerializer<Set<Object>, LinkedHashSet<Object>> jdkImmutableSetSerializer =
                new UnmodifiableCollectionSerializer<>(LinkedHashSet::new, Set::copyOf);
        kryo.addDefaultSerializer(Set.of().getClass(), jdkImmutableSetSerializer);
        kryo.addDefaultSerializer(Set.of(1).getClass(), jdkImmutableSetSerializer);

        UnmodifiableMapSerializer<Map<Object, Object>, LinkedHashMap<Object, Object>> jdkImmutableMapSerializer =
                new UnmodifiableMapSerializer<>(LinkedHashMap::new, Map::copyOf);
        kryo.addDefaultSerializer(Map.of().getClass(), jdkImmutableMapSerializer);
        kryo.addDefaultSerializer(Map.of(1, 1).getClass(), jdkImmutableMapSerializer);

        // 3. Arrays.asList(...)
        kryo.addDefaultSerializer(Arrays.asList().getClass(), new ArraysAsListSerializer());

        // 4. Collections.empty* / singleton*
        kryo.addDefaultSerializer(Collections.emptyList().getClass(), new EmptySerializer<>(Collections::emptyList));
        kryo.addDefaultSerializer(Collections.emptySet().getClass(), new EmptySerializer<>(Collections::emptySet));
        kryo.addDefaultSerializer(Collections.emptyMap().getClass(), new EmptySerializer<>(Collections::emptyMap));
        kryo.addDefaultSerializer(Collections.singletonList(null).getClass(), new SingletonCollectionSerializer<>(Collections::singletonList));
        kryo.addDefaultSerializer(Collections.singleton(null).getClass(), new SingletonCollectionSerializer<>(Collections::singleton));
        kryo.addDefaultSerializer(Collections.singletonMap(null, null).getClass(), new SingletonMapSerializer());
    }

    private static final class UnmodifiableCollectionSerializer<T extends Collection<?>, M extends Collection<Object>>
            extends Serializer<T> {
        private final java.util.function.Supplier<M> mutableFactory;
        private final Function<M, T> wrapper;

        UnmodifiableCollectionSerializer(java.util.function.Supplier<M> mutableFactory, Function<M, T> wrapper) {
            this.mutableFactory = mutableFactory;
            this.wrapper = wrapper;
            setImmutable(true);
        }

        @Override
        public void write(Kryo kryo, Output output, T object) {
            output.writeVarInt(object.size(), true);
            for (Object element : object) {
                kryo.writeClassAndObject(output, element);
            }
        }

        @Override
        public T read(Kryo kryo, Input input, Class<? extends T> type) {
            int size = input.readVarInt(true);
            M list = mutableFactory.get();
            for (int i = 0; i < size; i++) {
                list.add(kryo.readClassAndObject(input));
            }
            return wrapper.apply(list);
        }
    }

    private static final class UnmodifiableMapSerializer<T extends Map<?, ?>, M extends Map<Object, Object>>
            extends Serializer<T> {
        private final java.util.function.Supplier<M> mutableFactory;
        private final Function<M, T> wrapper;

        UnmodifiableMapSerializer(java.util.function.Supplier<M> mutableFactory, Function<M, T> wrapper) {
            this.mutableFactory = mutableFactory;
            this.wrapper = wrapper;
            setImmutable(true);
        }

        @Override
        public void write(Kryo kryo, Output output, T object) {
            output.writeVarInt(object.size(), true);
            for (Map.Entry<?, ?> entry : object.entrySet()) {
                kryo.writeClassAndObject(output, entry.getKey());
                kryo.writeClassAndObject(output, entry.getValue());
            }
        }

        @Override
        public T read(Kryo kryo, Input input, Class<? extends T> type) {
            int size = input.readVarInt(true);
            M map = mutableFactory.get();
            for (int i = 0; i < size; i++) {
                Object key = kryo.readClassAndObject(input);
                Object value = kryo.readClassAndObject(input);
                map.put(key, value);
            }
            return wrapper.apply(map);
        }
    }

    private static final class ArraysAsListSerializer extends Serializer<List<?>> {
        @Override
        public void write(Kryo kryo, Output output, List<?> object) {
            output.writeVarInt(object.size(), true);
            for (Object element : object) {
                kryo.writeClassAndObject(output, element);
            }
        }

        @Override
        public List<?> read(Kryo kryo, Input input, Class<? extends List<?>> type) {
            int size = input.readVarInt(true);
            Object[] array = new Object[size];
            for (int i = 0; i < size; i++) {
                array[i] = kryo.readClassAndObject(input);
            }
            return Arrays.asList(array);
        }
    }

    private static final class EmptySerializer<T> extends Serializer<T> {
        private final java.util.function.Supplier<T> supplier;

        EmptySerializer(java.util.function.Supplier<T> supplier) {
            this.supplier = supplier;
            setImmutable(true);
        }

        @Override
        public void write(Kryo kryo, Output output, T object) {
            // 空集合无需写入内容
        }

        @Override
        public T read(Kryo kryo, Input input, Class<? extends T> type) {
            return supplier.get();
        }
    }

    private static final class SingletonCollectionSerializer<T extends Collection<?>> extends Serializer<T> {
        private final Function<Object, T> factory;

        SingletonCollectionSerializer(Function<Object, T> factory) {
            this.factory = factory;
            setImmutable(true);
        }

        @Override
        public void write(Kryo kryo, Output output, T object) {
            kryo.writeClassAndObject(output, object.iterator().next());
        }

        @Override
        public T read(Kryo kryo, Input input, Class<? extends T> type) {
            return factory.apply(kryo.readClassAndObject(input));
        }
    }

    private static final class SingletonMapSerializer extends Serializer<Map<?, ?>> {
        SingletonMapSerializer() {
            setImmutable(true);
        }

        @Override
        public void write(Kryo kryo, Output output, Map<?, ?> object) {
            Map.Entry<?, ?> entry = object.entrySet().iterator().next();
            kryo.writeClassAndObject(output, entry.getKey());
            kryo.writeClassAndObject(output, entry.getValue());
        }

        @Override
        public Map<?, ?> read(Kryo kryo, Input input, Class<? extends Map<?, ?>> type) {
            Object key = kryo.readClassAndObject(input);
            Object value = kryo.readClassAndObject(input);
            return Collections.singletonMap(key, value);
        }
    }
}
