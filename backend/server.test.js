const assert = require("node:assert/strict");
const { after, before, test } = require("node:test");
const WebSocket = require("ws");
const { createServer } = require("./server");

const application = createServer({ merchantId: "SHOP001" });
let baseUrl;
let wsUrl;

before(async () => {
  const address = await application.listen(0, "127.0.0.1");
  baseUrl = `http://127.0.0.1:${address.port}`;
  wsUrl = `ws://127.0.0.1:${address.port}/events`;
});

after(async () => application.close());

test("health endpoint identifies demo mode", async () => {
  const response = await fetch(`${baseUrl}/api/health`);
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { status: "ok", mode: "DEMO_ONLY" });
});

test("creates a demo event, broadcasts it, and blocks duplicate transactions", async () => {
  const socket = new WebSocket(wsUrl);
  await new Promise((resolve, reject) => {
    socket.once("open", resolve);
    socket.once("error", reject);
  });
  const received = new Promise((resolve) => socket.once("message", (data) => resolve(JSON.parse(data))));
  let receivedCount = 0;
  socket.on("message", () => { receivedCount += 1; });
  const payload = {
    merchantId: "SHOP001",
    payeeUpiId: "merchant@upi",
    amount: 50000,
    mode: "DEMO",
    transactionId: "DEMO-TEST-0001"
  };
  const first = await fetch(`${baseUrl}/api/demo/payment`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(payload)
  });
  assert.equal(first.status, 201);
  const event = await first.json();
  assert.equal(event.status, "DEMO_ONLY");
  assert.equal(event.amount, 50000);
  assert.deepEqual(await received, event);

  const duplicate = await fetch(`${baseUrl}/api/demo/payment`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(payload)
  });
  assert.equal(duplicate.status, 200);
  assert.equal((await duplicate.json()).duplicate, true);
  await new Promise((resolve) => setTimeout(resolve, 25));
  assert.equal(receivedCount, 1);

  const conflicting = await fetch(`${baseUrl}/api/demo/payment`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ ...payload, amount: 50001 })
  });
  assert.equal(conflicting.status, 409);
  socket.close();
});

test("generates a unique server transaction ID when omitted", async () => {
  const makeRequest = () => fetch(`${baseUrl}/api/demo/payment`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      merchantId: "SHOP001",
      payeeUpiId: "merchant@upi",
      amount: 125,
      mode: "DEMO"
    })
  });
  const firstResponse = await makeRequest();
  const secondResponse = await makeRequest();
  assert.equal(firstResponse.status, 201);
  assert.equal(secondResponse.status, 201);
  const first = await firstResponse.json();
  const second = await secondResponse.json();
  assert.match(first.transactionId, /^DEMO[a-f0-9]{32}$/);
  assert.notEqual(first.transactionId, second.transactionId);
});

test("rejects malformed, non-DEMO, and invalid-amount requests", async () => {
  const valid = {
    merchantId: "SHOP001",
    payeeUpiId: "merchant@upi",
    amount: 100,
    mode: "DEMO",
    transactionId: "DEMO-TEST-0002"
  };
  for (const patch of [
    { payeeUpiId: "not-an-upi-id" },
    { amount: 1.5 },
    { amount: 0 },
    { mode: "LIVE" },
    { merchantId: "OTHER" }
  ]) {
    const response = await fetch(`${baseUrl}/api/demo/payment`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ ...valid, ...patch })
    });
    assert.equal(response.status, 400);
  }

  const malformedJson = await fetch(`${baseUrl}/api/demo/payment`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: '{"merchantId":'
  });
  assert.equal(malformedJson.status, 400);
});

test("returns only this merchant's demo transaction history", async () => {
  const response = await fetch(`${baseUrl}/api/demo/transactions?merchantId=SHOP001&limit=10`);
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.mode, "DEMO_ONLY");
  assert.ok(body.transactions.some((item) => item.transactionId === "DEMO-TEST-0001"));
  assert.equal((await fetch(`${baseUrl}/api/demo/transactions?merchantId=wrong`)).status, 400);
  assert.equal((await fetch(`${baseUrl}/api/demo/transactions?merchantId=SHOP001&limit=1001`)).status, 400);
});
