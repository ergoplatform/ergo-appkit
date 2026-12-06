package org.ergoplatform.appkit

import org.bouncycastle.asn1.sec.SECNamedCurves
import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.math.ec.ECPoint
import scorex.util.encode.Base16
import sigma.ast._
import sigma.ast.Constant
import sigma.crypto.CryptoConstants
import sigma.serialization.ValueSerializer
import sigma.serialization.generators.ObjectGenerators
import org.ergoplatform.sdk.JavaHelpers._
import sigma.Evaluation.fromDslTuple
import sigma.Coll

class ErgoValueSpec extends TestingBase with AppkitTestingCommon with ObjectGenerators {

  def constToHex[T <: SType](c: Constant[T]): String = {
    val bytes = ValueSerializer.serialize(c)
    val hex = Base16.encode(bytes)
    hex
  }

  property("create from sigma Constant hex") {
    val hex = "05e012"
    val v = ErgoValue.fromHex(hex)
    v.getValue shouldBe 1200L
    v.getType shouldBe ErgoType.longType()
  }

  property("ErgoValue with collection (hex test vector)") {
    val coll = Coll(
      Coll[Byte](1, 2, 3),
      Coll[Byte](10, 20)
    )

    val c = Constant[SCollection[SCollection[SByte.type]]](coll, SCollection(SCollection(SByte)))
    val hex = constToHex(c)
    hex shouldBe "1a0203010203020a14"

    val t = ErgoType.collType(ErgoType.byteType)
    val collV = ErgoValue.of(coll.asInstanceOf[Coll[Coll[java.lang.Byte]]], t)
    collV.toHex shouldBe hex
  }

  property("ErgoValue with pair (hex test vector)") {
    val tuple = (10.toByte, 20L)
    val tupSType = STuple(SByte, SLong)
    val c = Constant[STuple](fromDslTuple(tuple, tupSType), tupSType)
    val hex = constToHex(c)
    hex shouldBe "3e050a28"

    val t = ErgoType.pairType(ErgoType.byteType, ErgoType.longType())
    val tupleV = ErgoValue.pairOf(ErgoValue.of(tuple._1), ErgoValue.of(tuple._2))
    tupleV.getType shouldBe t
    tupleV.toHex shouldBe hex
    ErgoValue.fromHex(hex) shouldBe tupleV
  }

  property("fromHex/toHex roundtrip") {
    def test[T <: SType](tpe: T) = {
      implicit val wWrapped = wrappedTypeGen(tpe)
      forAll { v: T#WrappedType =>
        val c = Constant(v, tpe)
        val hex = constToHex(c)
        val ev = ErgoValue.fromHex(hex)
        ev.toHex shouldBe hex
        ev.getValue shouldBe v
      }
    }
    test(SByte)
    test(SShort)
    test(SInt)
    test(SLong)
    test(SBigInt)
    test(SGroupElement)
    test(SSigmaProp)
    test(SAvlTree)
  }

  property("checkTypeDeclaration") {
    val intErgoValue = ErgoValue.of(1)

    val intValue: Integer = intErgoValue.getValue

    intValue shouldBe 1
  }

  property("ErgoValue.of(ECPoint) validates curve and point validity") {
    val secp256k1 = CustomNamedCurves.getByName("secp256k1")
    val genEv = ErgoValue.of(secp256k1.getG)
    genEv.getType shouldBe ErgoType.groupElementType()

    val idEv = ErgoValue.of(secp256k1.getCurve.getInfinity)
    idEv.getType shouldBe ErgoType.groupElementType()

    // Also verify compatibility with Ergo's CryptoConstants.dlogGroup curve
    val encodedGen = org.ergoplatform.sdk.JavaHelpers.SigmaDsl.GroupElement(CryptoConstants.dlogGroup.generator).getEncoded.toArray
    val decodedOnCurve = secp256k1.getCurve.decodePoint(encodedGen)
    ErgoValue.of(decodedOnCurve).getType shouldBe ErgoType.groupElementType()

    // Verify canonicalization of ECCurve.Fp-backed secp256k1 points (SECNamedCurves / ECNamedCurveTable)
    // so downstream SecP256K1Point arithmetic does not fail with ClassCastException
    val dslGen = org.ergoplatform.sdk.JavaHelpers.SigmaDsl.groupGenerator
    val secEv = ErgoValue.of(SECNamedCurves.getByName("secp256k1").getG)
    dslGen.multiply(secEv.getValue) shouldBe dslGen.multiply(genEv.getValue)
    val x9Ev = ErgoValue.of(ECNamedCurveTable.getByName("secp256k1").getG)
    dslGen.multiply(x9Ev.getValue) shouldBe dslGen.multiply(genEv.getValue)

    an[IllegalArgumentException] should be thrownBy ErgoValue.of(null: ECPoint)

    val p256Params = CustomNamedCurves.getByName("secp256r1")
    an[IllegalArgumentException] should be thrownBy ErgoValue.of(p256Params.getG)

    // (1, 1) does not satisfy y^2 = x^3 + 7 (mod p)
    val offCurve = secp256k1.getCurve.createPoint(java.math.BigInteger.ONE, java.math.BigInteger.ONE)
    offCurve.isValid shouldBe false
    an[IllegalArgumentException] should be thrownBy ErgoValue.of(offCurve)
  }

  property("ErgoValue.fromHex rejects trailing bytes and non-evaluated AST values") {
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex(null)
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex("")

    // Valid LongConstant(1200L) is "05e012"; trailing bytes must fail
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex("05e01200")

    // Non-evaluated AST expression (Height) must fail with IllegalArgumentException instead of ClassCastException
    val heightHex = Base16.encode(ValueSerializer.serialize(Height))
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex(heightHex)

    // Non-Constant EvaluatedValue AST nodes (Tuple / ConcreteCollection) must also fail cleanly
    // instead of throwing AssertionError or returning type-corrupted ErgoValue instances
    val tupleHeightHex = Base16.encode(ValueSerializer.serialize(Tuple(IndexedSeq(Height, Height))))
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex(tupleHeightHex)

    val collHeightHex = Base16.encode(ValueSerializer.serialize(ConcreteCollection(IndexedSeq(Height), SInt)))
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex(collHeightHex)

    val tupleConstHex = Base16.encode(ValueSerializer.serialize(Tuple(IndexedSeq(IntConstant(1), IntConstant(2)))))
    an[IllegalArgumentException] should be thrownBy ErgoValue.fromHex(tupleConstHex)
  }
}
