package com.bardject.safeguard.ui.settings.about

data class Wallet(
    val label: String,
    val address: String
) {
    companion object {
        val ALL = listOf(
            Wallet("Bitcoin (BTC)", "bc1q8ent9dhs870vu2gx3lvqpt74nskmcpg2ffq72s"),
            Wallet("Ethereum / USDC (ETH, Base, Arbitrum, Polygon)", "0xb326eFb6CC4D8B8aAe69cc28CFa0e879FDAF9665"),
            Wallet("USD Coin (USDC, Solana)", "8uymLM8FEMHsNdzNeKUoGDzF69nUE9vhiaMcYCxd4smb"),
            Wallet("Tether (USDT, TRC-20)", "TYn6373reGjW7bRVLg2KrGH7fVPiCEp2ie"),
            Wallet("Monero (XMR)", "89WvFD2EfLA4SwvRXEyn3iBHyNT1zDdNE8ghzjyhBNnpToqV3H5pJJX98Q7R5jhQkdWhMafprpC44Nau1HpkaLYLMEMSxTg")
        )
    }
}