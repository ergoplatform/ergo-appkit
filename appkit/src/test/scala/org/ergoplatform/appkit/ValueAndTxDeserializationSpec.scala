package org.ergoplatform.appkit

import org.ergoplatform.appkit.impl.{BlockchainContextBase, SignedInputImpl, SignedTransactionImpl}
import org.ergoplatform.sdk.{ReducedErgoLikeTransaction, ReducedErgoLikeTransactionSerializer, ReducedInputData}
import org.ergoplatform.{ErgoBoxCandidate, ErgoLikeTransaction, ErgoLikeTransactionSerializer, Input, UnsignedErgoLikeTransaction, UnsignedInput}
import org.scalatest.matchers.should.Matchers
import org.scalatest.propspec.AnyPropSpec
import scorex.crypto.authds.ADKey
import sigma.ast.{ConcreteCollection, ErgoTree, EvaluatedValue, GroupGenerator, Height, IntConstant, SInt, SType, TrueLeaf, Tuple}
import sigma.data.TrivialProp
import sigma.interpreter.{ContextExtension, ProverResult}
import sigma.serialization.SigmaSerializer
import sigmastate.interpreter.Interpreter.ReductionResult

class ValueAndTxDeserializationSpec extends AnyPropSpec with Matchers {

  private def buildMinimalSignedTx(ext: ContextExtension = ContextExtension.empty): ErgoLikeTransaction = {
    val boxId = ADKey @@ Array.fill[Byte](32)(1.toByte)
    val input = Input(boxId, ProverResult(Array.emptyByteArray, ext))
    val outBox = new ErgoBoxCandidate(
      value = 1000000L,
      ergoTree = ErgoTree.fromProposition(TrueLeaf.toSigmaProp),
      creationHeight = 1
    )
    new ErgoLikeTransaction(IndexedSeq(input), IndexedSeq.empty, IndexedSeq(outBox))
  }

  private def buildMinimalReducedTx(): ReducedErgoLikeTransaction = {
    val boxId = ADKey @@ Array.fill[Byte](32)(3.toByte)
    val input = new UnsignedInput(boxId)
    val outBox = new ErgoBoxCandidate(
      value = 1000000L,
      ergoTree = ErgoTree.fromProposition(TrueLeaf.toSigmaProp),
      creationHeight = 1
    )
    val unsigned = new UnsignedErgoLikeTransaction(IndexedSeq(input), IndexedSeq.empty, IndexedSeq(outBox))
    ReducedErgoLikeTransaction(unsigned, Seq(ReducedInputData(ReductionResult(TrivialProp.TrueProp, 0L), ContextExtension.empty)), 100)
  }

  private def newColdClient(): ColdErgoClient =
    new ColdErgoClient(NetworkType.MAINNET, Parameters.ColdClientMaxBlockCost, Parameters.ColdClientBlockVersion)

  property("parseSignedTransaction rejects cost > Int.MaxValue and trailing bytes") {
    val tx = buildMinimalSignedTx()

    newColdClient().execute { ctx: BlockchainContext =>
      // Valid round-trip
      val wValid = SigmaSerializer.startWriter()
      ErgoLikeTransactionSerializer.serialize(tx, wValid)
      wValid.putUInt(12345L)
      val parsed = ctx.parseSignedTransaction(wValid.toBytes)
      parsed.getCost shouldBe 12345
      parsed.getId shouldBe tx.id

      // Cost > Int.MaxValue (0x80000000L) must throw IllegalArgumentException instead of wrapping negative
      val wOverflow = SigmaSerializer.startWriter()
      ErgoLikeTransactionSerializer.serialize(tx, wOverflow)
      wOverflow.putUInt(Integer.MAX_VALUE.toLong + 1L)
      an[IllegalArgumentException] should be thrownBy ctx.parseSignedTransaction(wOverflow.toBytes)

      // Trailing bytes after signed tx must be rejected
      val withTrailing = wValid.toBytes :+ 0x42.toByte
      an[IllegalArgumentException] should be thrownBy ctx.parseSignedTransaction(withTrailing)

      // Null input must be rejected
      an[IllegalArgumentException] should be thrownBy ctx.parseSignedTransaction(null)
    }
  }

  property("parseReducedTransaction rejects trailing bytes and null input") {
    val reduced = buildMinimalReducedTx()

    newColdClient().execute { ctx: BlockchainContext =>
      val w = SigmaSerializer.startWriter()
      ReducedErgoLikeTransactionSerializer.serialize(reduced, w)
      val validBytes = w.toBytes
      ctx.parseReducedTransaction(validBytes).getId shouldBe reduced.unsignedTx.id

      val withTrailing = validBytes :+ 0x01.toByte
      an[IllegalArgumentException] should be thrownBy ctx.parseReducedTransaction(withTrailing)
      an[IllegalArgumentException] should be thrownBy ctx.parseReducedTransaction(null)
    }
  }

  property("SignedInputImpl.getContextVars rejects non-Constant entries with IllegalArgumentException") {
    val rawMap: Map[Byte, Any] = Map(0.toByte -> Height)
    val ext = ContextExtension(rawMap.asInstanceOf[Map[Byte, EvaluatedValue[_ <: SType]]])
    val tx = buildMinimalSignedTx(ext)

    newColdClient().execute { ctx: BlockchainContext =>
      val signedTx = new SignedTransactionImpl(ctx.asInstanceOf[BlockchainContextBase], tx, 100)
      val signedInput = new SignedInputImpl(signedTx, tx.inputs.head)
      an[IllegalArgumentException] should be thrownBy signedInput.getContextVars

      // Wire-deserialized non-Constant EvaluatedValue nodes (Tuple / ConcreteCollection) must also be rejected
      val wireBadValues: Seq[EvaluatedValue[_ <: SType]] = Seq(
        Tuple(IndexedSeq(Height, Height)),
        ConcreteCollection(IndexedSeq(Height), SInt),
        Tuple(IndexedSeq(IntConstant(1), IntConstant(2)))
      )
      wireBadValues.foreach { badVal =>
        val wireTx = buildMinimalSignedTx(ContextExtension(Map(0.toByte -> badVal)))
        val w = SigmaSerializer.startWriter()
        ErgoLikeTransactionSerializer.serialize(wireTx, w)
        w.putUInt(100L)
        val parsed = ctx.parseSignedTransaction(w.toBytes)
        an[IllegalArgumentException] should be thrownBy parsed.getSignedInputs.get(0).getContextVars
      }

      // Valid Constant and GroupGenerator entries succeed through wire round-trip
      val okTx = buildMinimalSignedTx(ContextExtension(Map(0.toByte -> IntConstant(42), 1.toByte -> GroupGenerator)))
      val wOk = SigmaSerializer.startWriter()
      ErgoLikeTransactionSerializer.serialize(okTx, wOk)
      wOk.putUInt(100L)
      val parsedOk = ctx.parseSignedTransaction(wOk.toBytes)
      val vars = parsedOk.getSignedInputs.get(0).getContextVars
      vars.get(0.toByte).getValue shouldBe 42
      vars.get(1.toByte).getType shouldBe ErgoType.groupElementType()
    }
  }
}
