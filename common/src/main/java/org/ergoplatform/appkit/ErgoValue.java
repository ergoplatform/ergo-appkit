package org.ergoplatform.appkit;

import org.bouncycastle.crypto.ec.CustomNamedCurves;
import org.bouncycastle.math.ec.ECCurve;
import org.bouncycastle.math.ec.ECPoint;
import org.ergoplatform.ErgoBox;
import sigma.data.Iso;
import org.ergoplatform.sdk.JavaHelpers;
import scala.Tuple2;
import scorex.util.encode.Base16;
import sigma.data.AvlTreeData;
import sigma.ast.SType;

import sigma.crypto.Platform;
import sigma.serialization.SigmaByteReader;
import sigma.serialization.SigmaSerializer;
import sigma.serialization.ValueSerializer$;
import sigma.Coll;
import sigma.AvlTree;
import sigma.BigInt;
import sigma.Box;
import sigma.GroupElement;

import java.math.BigInteger;
import java.util.Objects;

/**
 * This class is used to represent any valid value of ErgoScript language.
 * Any such value comes equipped with {@link ErgoType} descriptor.
 */
public class ErgoValue<T> {
    private final T _value;
    private final ErgoType<T> _type;

    ErgoValue(T value, ErgoType<T> type) {
        _value = value;
        _type = type;
    }

    public T getValue() {
        return _value;
    }

    public ErgoType<T> getType() {
        return _type;
    }

    /**
     * Encode this value as Base16 hex string.
     * 1) it transforms this value into {@link Values.ConstantNode} of sigma.
     * 2) it serializes the constant into byte array using {@link sigma.serialization.ConstantSerializer}
     * 3) the bytes are encoded using Base16 encoder into string
     * @return hex string of serialized bytes
     */
    public String toHex() {
        sigma.ast.EvaluatedValue<SType> c = AppkitIso.isoErgoValueToSValue().to(this);
        byte[] bytes = ValueSerializer$.MODULE$.serialize((sigma.ast.Value<SType>) c);
        return Base16.encode(bytes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(_type, _value);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof ErgoValue) {
           ErgoValue<?> other = (ErgoValue<?>)obj;
           return Objects.equals(_type, other._type) && Objects.equals(_value, other._value);
        }
        else
          return false;
    }

    @Override
    public String toString() {
        return "ErgoValue(" + _value.toString() + ", " + _type.toString() + ")";
    }

    static public ErgoValue<Byte> of(byte value) {
        return new ErgoValue((Object) value, ErgoType.byteType());
    }

    static public ErgoValue<Short> of(short value) {
        return new ErgoValue((Object) value, ErgoType.shortType());
    }

    static public ErgoValue<Integer> of(int value) {
        return new ErgoValue((Object) value, ErgoType.integerType());
    }

    static public ErgoValue<Long> of(long value) {
        return new ErgoValue((Object) value, ErgoType.longType());
    }

    static public ErgoValue<Boolean> of(boolean value) {
        return new ErgoValue((Object) value, ErgoType.booleanType());
    }

    static public ErgoValue<?> unit() {
        return AppkitHelpers.UnitErgoVal();
    }

    static public ErgoValue<BigInt> of(BigInteger value) {
        return new ErgoValue<>(JavaHelpers.SigmaDsl().BigInt(value), ErgoType.bigIntType());
    }

    private static final ECCurve SECP256K1_CURVE = CustomNamedCurves.getByName("secp256k1").getCurve();

    static public ErgoValue<GroupElement> of(ECPoint value) {
        if (value == null) {
            throw new IllegalArgumentException("ECPoint cannot be null");
        }
        if (!SECP256K1_CURVE.equals(value.getCurve()) || !value.isValid()) {
            throw new IllegalArgumentException("ECPoint must be a valid point on secp256k1");
        }
        ECPoint canonical = SECP256K1_CURVE.importPoint(value);
        GroupElement ge = JavaHelpers.SigmaDsl().GroupElement(new Platform.Ecp(canonical));
        return new ErgoValue<>(ge, ErgoType.groupElementType());
    }

    static public ErgoValue<GroupElement> of(GroupElement ge) {
        return new ErgoValue<>(ge, ErgoType.groupElementType());
    }

    static public ErgoValue<sigma.SigmaProp> of(sigma.data.SigmaBoolean value) {
        return new ErgoValue<>(JavaHelpers.SigmaDsl().SigmaProp(value), ErgoType.sigmaPropType());
    }

    static public ErgoValue<sigma.SigmaProp> of(org.ergoplatform.appkit.SigmaProp value) {
        return new ErgoValue<>(JavaHelpers.SigmaDsl().SigmaProp(value.getSigmaBoolean()), ErgoType.sigmaPropType());
    }

    static public ErgoValue<AvlTree> of(AvlTreeData value) {
        return new ErgoValue<>(JavaHelpers.SigmaDsl().avlTree(value), ErgoType.avlTreeType());
    }

    static public ErgoValue<Box> of(ErgoBox value) {
        return of(JavaHelpers.SigmaDsl().Box(value));
    }

    static public ErgoValue<Box> of(Box value) {
        return new ErgoValue<>(value, ErgoType.boxType());
    }

    static public ErgoValue<Coll<Byte>> of(byte[] arr) {
        Coll value = JavaHelpers.collFrom(arr);
        ErgoType<Coll<Byte>> type = ErgoType.collType(ErgoType.byteType());
        return new ErgoValue<Coll<Byte>>(value, type);
    }

    static public ErgoValue<Coll<Long>> of(long[] arr) {
        return new ErgoValue<Coll<Long>>((Coll) JavaHelpers.collFrom(arr),
            ErgoType.collType(ErgoType.longType()));
    }

    static public ErgoValue<Coll<Boolean>> of(boolean[] arr) {
        return new ErgoValue<Coll<Boolean>>((Coll) JavaHelpers.collFrom(arr),
            ErgoType.collType(ErgoType.booleanType()));
    }

    static public ErgoValue<Coll<Short>> of(short[] arr) {
        return new ErgoValue<Coll<Short>>((Coll) JavaHelpers.collFrom(arr),
            ErgoType.collType(ErgoType.shortType()));
    }

    static public ErgoValue<Coll<Integer>> of(int[] arr) {
        return new ErgoValue<Coll<Integer>>((Coll) JavaHelpers.collFrom(arr),
            ErgoType.collType(ErgoType.integerType()));
    }

    static public <A, B> ErgoValue<Tuple2<A, B>> pairOf(ErgoValue<A> val1, ErgoValue<B> val2) {
        return new ErgoValue<>(new Tuple2<>(val1.getValue(), val2.getValue()),
            ErgoType.pairType(val1.getType(), val2.getType()));
    }
    static public <T> ErgoValue<Coll<T>> of(T[] arr, ErgoType<T> tT) {
        Coll<T> value = JavaHelpers.SigmaDsl().Colls().fromArray(arr, tT.getRType());
        return new ErgoValue<>(value, ErgoType.collType(tT));
    }

    static public <T> ErgoValue<Coll<T>> of(Coll<T> coll, ErgoType<T> tT) {
        return new ErgoValue<>(coll, ErgoType.collType(tT));
    }

    static public <T> ErgoValue<T> of(T value, ErgoType<T> tT) {
        return new ErgoValue<>(value, tT);
    }

    /**
     * Creates ErgoValue from hex encoded serialized bytes of Constant values.
     * <p>
     * In order to create ErgoValue you need to provide both value instance and
     * ErgoType descriptor. This is similar to how values are represented in sigma
     * ConstantNode. Each ConstantNode also have value instance and `tpe: SType`
     * descriptor.
     * Thus having ConstantNode we can use `Iso.isoErgoValueToSValue.from` method of to
     * convert ConstantNode to ErgoValue.
     *
     * @param hex the string is obtained as hex encoding of serialized ConstantNode.
     *            (The bytes obtained by ConstantSerializer in sigma)
     * @return new deserialized ErgoValue instance
     */
    static public ErgoValue<?> fromHex(String hex) {
        if (hex == null || hex.isEmpty()) {
            throw new IllegalArgumentException("Hex string cannot be null or empty");
        }
        byte[] bytes = JavaHelpers.decodeStringToBytes(hex);
        SigmaByteReader r = SigmaSerializer.startReader(bytes, 0);
        sigma.ast.Value<SType> v = ValueSerializer$.MODULE$.deserialize(r);
        if (r.remaining() != 0) {
            throw new IllegalArgumentException(
                "Unexpected trailing bytes after serialized ErgoValue: " + r.remaining());
        }
        if (!(v instanceof sigma.ast.Constant)) {
            throw new IllegalArgumentException(
                "Serialized ErgoValue is not a Constant: " + v);
        }
        @SuppressWarnings("unchecked")
        sigma.ast.Constant<SType> c = (sigma.ast.Constant<SType>) v;
        ErgoValue<?> res = AppkitIso.isoErgoValueToSValue().from(c);
        return res;
    }
}
