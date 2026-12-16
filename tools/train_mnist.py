#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
训练手写数字识别模型（MNIST）→ 导出给 App 离线推理的 assets/digit_mlp.bin。

用法：
  python3 tools/train_mnist.py            # 训练（需要 numpy；MNIST 数据从网络下载到 /tmp/opencode-test/mnist）
输出：
  android/app/src/main/assets/digit_mlp.bin
布局（小端）：magic "KMN1" | hidden:int32 | W1[hidden*784] f32 | b1[hidden] f32 | W2[10*hidden] f32 | b2[10] f32

神经网络：784 → hidden(ReLU) → 10(softmax)，纯全连接，推理就是矩阵乘法（Kotlin 里 ~0.5ms）。
"""
import os, struct, sys, gzip, urllib.request
import numpy as np

MNIST_URL = "https://storage.googleapis.com/tensorflow/tf-keras-datasets/mnist.npz"
OUT = os.path.join(os.path.dirname(__file__), "..", "android", "app", "src", "main", "assets", "digit_mlp.bin")


def load_mnist():
    cache = "/tmp/opencode-test/mnist.npz"
    if not os.path.exists(cache):
        os.makedirs(os.path.dirname(cache), exist_ok=True)
        for url in (MNIST_URL, ALT_URL):
            try:
                print("downloading", url)
                urllib.request.urlretrieve(url, cache)
                break
            except Exception as e:
                print("fail", e)
    d = np.load(cache)
    xtr = d["x_train"].astype(np.float32) / 255.0
    ytr = d["y_train"].astype(np.int64)
    xte = d["x_test"].astype(np.float32) / 255.0
    yte = d["y_test"].astype(np.int64)
    return xtr.reshape(-1, 784), ytr, xte.reshape(-1, 784), yte


def augment_shift(x, rng):
    """随机 ±1px 平移，提升手写位置/大小鲁棒性。"""
    out = x.reshape(-1, 28, 28).copy()
    dx = rng.integers(-1, 2, len(x)); dy = rng.integers(-1, 2, len(x))
    res = np.zeros_like(out)
    for i in range(len(x)):
        ys = slice(max(0, dy[i]), 28 + min(0, dy[i]))
        xs = slice(max(0, dx[i]), 28 + min(0, dx[i]))
        yd = slice(max(0, -dy[i]), 28 + min(0, -dy[i]))
        xd = slice(max(0, -dx[i]), 28 + min(0, -dx[i]))
        res[i, yd, xd] = out[i, ys, xs]
    return res.reshape(-1, 784), (dx, dy)


def train(x, y, hidden=128, epochs=5, batch=128, lr=0.15, seed=7):
    rng = np.random.default_rng(seed)
    n = x.shape[0]
    w1 = (rng.standard_normal((784, hidden)) * np.sqrt(2.0 / 784)).astype(np.float32)
    b1 = np.zeros(hidden, np.float32)
    w2 = (rng.standard_normal((hidden, 10)) * np.sqrt(1.0 / hidden)).astype(np.float32)
    b2 = np.zeros(10, np.float32)
    for ep in range(epochs):
        idx = rng.permutation(n)
        xep, _ = augment_shift(x, rng)
        for s in range(0, n, batch):
            bi = idx[s:s + batch]
            xb = xep[bi]; yb = y[bi]
            # forward
            z1 = xb @ w1 + b1
            h1 = np.maximum(z1, 0)
            z2 = h1 @ w2 + b2
            z2 -= z2.max(axis=1, keepdims=True)
            e = np.exp(z2); p = e / e.sum(axis=1, keepdims=True)
            # grad
            dz2 = p; dz2[np.arange(len(bi)), yb] -= 1; dz2 /= len(bi)
            dw2 = h1.T @ dz2; db2 = dz2.sum(0)
            dh1 = dz2 @ w2.T
            dz1 = dh1 * (z1 > 0)
            dw1 = xb.T @ dz1; db1 = dz1.sum(0)
            w2 -= lr * dw2; b2 -= lr * db2; w1 -= lr * dw1; b1 -= lr * db1
        # eval
        h = np.maximum(x @ w1 + b1, 0); z = h @ w2 + b2
        acc = (z.argmax(1) == y).mean()
        print(f"epoch {ep+1}: acc {acc:.4f}")
    return w1, b1, w2, b2


def export(w1, b1, w2, b2):
    hidden = b1.shape[0]
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "wb") as f:
        f.write(b"KMN1")
        f.write(struct.pack("<i", hidden))
        f.write(np.asarray(w1, np.float32).tobytes())   # [784*hidden] or [hidden*784]? 见下
        f.write(np.asarray(b1, np.float32).tobytes())
        f.write(np.asarray(w2, np.float32).tobytes())   # [hidden*10]
        f.write(np.asarray(b2, np.float32).tobytes())
    print("wrote", OUT, os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    xtr, ytr, xte, yte = load_mnist()
    print("train", xtr.shape, "test", xte.shape)
    w1, b1, w2, b2 = train(xtr, ytr, hidden=256, epochs=8)
    h = np.maximum(xte @ w1 + b1, 0); z = h @ w2 + b2
    print("test acc", (z.argmax(1) == yte).mean())
    # 导出时转置成「每行一个输出单元」的连续布局，方便 Kotlin 做 dot：
    # w1T[hidden][784] = w1.T ; w2T[10][hidden] = w2.T
    export(w1.T, b1, w2.T, b2)
