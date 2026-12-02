const crypto = require("node:crypto");
const http = require("node:http");
const express = require("express");
const { WebSocketServer, WebSocket } = require("ws");

const MAX_AMOUNT_PAISE = 100_000_000;
const MAX_TRANSACTIONS = 1_000;
const UPI_ID_PATTERN = /^[A-Za-z0-9._-]{2,100}@[A-Za-z0-9.-]{2,100}$/;
const TRANSACTION_ID_PATTERN = /^[A-Za-z0-9_-]{8,100}$/;

function createServer({ merchantId = process.env.MERCHANT_ID || "SHOP001" } = {}) {
  const app = express();
  app.disable("x-powered-by");
  app.use(express.json({ limit: "16kb", strict: true }));

  const server = http.createServer(app);
  const webSocketServer = new WebSocketServer({ noServer: true });
  const transactions = new Map();
  const transactionOrder = [];

  server.on("upgrade", (request, socket, head) => {
    const path = new URL(request.url, "http://localhost").pathname;
    if (path !== "/events") {
      socket.write("HTTP/1.1 404 Not Found\r\n\r\n");
      socket.destroy();
      return;
    }
    webSocketServer.handleUpgrade(request, socket, head, (webSocket) => {
      webSocketServer.emit("connection", webSocket, request);
    });
  });

  app.get("/api/health", (_request, response) => {
    response.json({ status: "ok", mode: "DEMO_ONLY" });
  });

  app.post("/api/demo/payment", (request, response) => {
    const body = request.body;
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return response.status(400).json({ error: "Request body must be a JSON object" });
    }
    const { merchantId: requestedMerchant, payeeUpiId, amount, mode, transactionId } = body;
    if (requestedMerchant !== merchantId) {
      return response.status(400).json({ error: "Unknown merchantId" });
    }
    if (typeof payeeUpiId !== "string" || !UPI_ID_PATTERN.test(payeeUpiId)) {
      return response.status(400).json({ error: "payeeUpiId must be a valid UPI ID" });
    }
    if (!Number.isSafeInteger(amount) || amount < 1 || amount > MAX_AMOUNT_PAISE) {
      return response.status(400).json({ error: "amount must be integer paise between 1 and 100000000" });
    }
    if (mode !== "DEMO") {
      return response.status(400).json({ error: "Only mode DEMO is supported" });
    }
    if (transactionId !== undefined &&
        (typeof transactionId !== "string" || !TRANSACTION_ID_PATTERN.test(transactionId))) {
      return response.status(400).json({ error: "transactionId must be 8-100 safe characters" });
    }

    const id = transactionId || `DEMO${crypto.randomUUID().replaceAll("-", "")}`;
    const existing = transactions.get(id);
    if (existing) {
      if (existing.event.merchantId !== requestedMerchant ||
          existing.payeeUpiId !== payeeUpiId ||
          existing.event.amount !== amount) {
        return response.status(409).json({ error: "transactionId was already used with different details" });
      }
      return response.status(200).json({ ...existing.event, duplicate: true });
    }

    const event = {
      event: "DEMO_PAYMENT_SUCCESS",
      transactionId: id,
      merchantId: requestedMerchant,
      amount,
      currency: "INR",
      status: "DEMO_ONLY",
      timestamp: new Date().toISOString()
    };
    const record = { event, payeeUpiId };
    transactions.set(id, record);
    transactionOrder.push(id);
    if (transactionOrder.length > MAX_TRANSACTIONS) {
      transactions.delete(transactionOrder.shift());
    }

    const payload = JSON.stringify(event);
    for (const client of webSocketServer.clients) {
      if (client.readyState === WebSocket.OPEN) client.send(payload);
    }
    response.status(201).json(event);
  });

  app.get("/api/demo/transactions", (request, response) => {
    const requestedMerchant = request.query.merchantId;
    if (requestedMerchant !== merchantId) {
      return response.status(400).json({ error: "A valid merchantId query parameter is required" });
    }
    const limit = request.query.limit === undefined ? 100 : Number(request.query.limit);
    if (!Number.isInteger(limit) || limit < 1 || limit > MAX_TRANSACTIONS) {
      return response.status(400).json({ error: `limit must be an integer between 1 and ${MAX_TRANSACTIONS}` });
    }
    const items = transactionOrder
      .slice(-limit)
      .reverse()
      .map((id) => transactions.get(id).event);
    response.json({ mode: "DEMO_ONLY", transactions: items });
  });

  app.use((error, _request, response, next) => {
    if (error?.type === "entity.parse.failed") {
      return response.status(400).json({ error: "Malformed JSON request body" });
    }
    next(error);
  });

  return {
    app,
    server,
    webSocketServer,
    listen(port = Number(process.env.PORT) || 3000, host = process.env.HOST || "0.0.0.0") {
      return new Promise((resolve, reject) => {
        server.once("error", reject);
        server.listen(port, host, () => {
          server.off("error", reject);
          resolve(server.address());
        });
      });
    },
    close() {
      return new Promise((resolve, reject) => {
        for (const client of webSocketServer.clients) client.close();
        webSocketServer.close((wsError) => {
          if (wsError) return reject(wsError);
          server.close((httpError) => httpError ? reject(httpError) : resolve());
        });
      });
    }
  };
}

if (require.main === module) {
  const application = createServer();
  application.listen().then(({ address, port }) => {
    console.log(`Demo merchant API listening on ${address}:${port}`);
    console.log("DEMO ONLY: no bank or payment provider is contacted.");
  }).catch((error) => {
    console.error("Failed to start demo backend:", error);
    process.exitCode = 1;
  });
}

module.exports = { createServer };
