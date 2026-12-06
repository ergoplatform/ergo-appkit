package org.ergoplatform.appkit.impl;

import org.ergoplatform.ErgoLikeTransaction;
import org.ergoplatform.ErgoLikeTransactionSerializer;
import org.ergoplatform.appkit.*;
import org.ergoplatform.sdk.ReducedErgoLikeTransaction;
import org.ergoplatform.sdk.ReducedErgoLikeTransactionSerializer;
import sigma.ast.ErgoTree;
import sigma.serialization.SigmaSerializer;
import sigma.serialization.SigmaByteReader;

public abstract class BlockchainContextBase implements BlockchainContext {
    protected final NetworkType _networkType;

    public BlockchainContextBase(NetworkType networkType) {
        _networkType = networkType;
    }

    @Override
    public ErgoContract newContract(ErgoTree ergoTree) {
        return new ErgoTreeContract(ergoTree, _networkType);
    }

    @Override
    public ErgoContract compileContract(Constants constants, String ergoScript) {
        return ErgoScriptContract.create(constants, ergoScript, _networkType, getParameters().getBlockVersion());
    }

    @Override
    public NetworkType getNetworkType() {
        return _networkType;
    }

    public abstract BlockchainParameters getParameters();

    @Override
    public ReducedTransaction parseReducedTransaction(byte[] txBytes) {
        if (txBytes == null) {
            throw new IllegalArgumentException("Reduced transaction bytes cannot be null");
        }
        SigmaByteReader r = SigmaSerializer.startReader(txBytes, 0);
        ReducedErgoLikeTransaction tx = ReducedErgoLikeTransactionSerializer.parse(r, getParameters().getBlockVersion());
        if (r.remaining() != 0) {
            throw new IllegalArgumentException(
                "Unexpected trailing bytes after reduced transaction: " + r.remaining());
        }
        return new ReducedTransactionImpl(this, tx);
    }

    @Override
    public SignedTransaction parseSignedTransaction(byte[] txBytes) {
        if (txBytes == null) {
            throw new IllegalArgumentException("Signed transaction bytes cannot be null");
        }
        SigmaByteReader r = SigmaSerializer.startReader(txBytes, 0);
        ErgoLikeTransaction tx = ErgoLikeTransactionSerializer.parse(r);
        long rawCost = r.getUInt();
        if (rawCost < 0 || rawCost > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Signed transaction cost exceeds Int.MaxValue: " + rawCost);
        }
        if (r.remaining() != 0) {
            throw new IllegalArgumentException(
                "Unexpected trailing bytes after signed transaction: " + r.remaining());
        }
        return new SignedTransactionImpl(this, tx, (int) rawCost);
    }
}
