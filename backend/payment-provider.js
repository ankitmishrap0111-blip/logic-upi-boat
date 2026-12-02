class PaymentProvider {
  async createPayment(_request) {
    throw new Error("Real payment providers are not configured in this demo");
  }

  async verifyPayment(_providerReference) {
    throw new Error("Real payment providers are not configured in this demo");
  }

  async processWebhook(_request) {
    throw new Error("Real payment providers are not configured in this demo");
  }
}

module.exports = { PaymentProvider };
