# Protocol legal and feasibility matrix (PX-01)

**Status:** DRAFT for owner and counsel decision, 2026-12-11. This is an engineering inventory of facts and open questions, **not legal advice**. No protocol leaves BLOCKED or OPEN until the decision column is filled and signed by the owner.

| Family | HSD 0.8.5 routes | Licensed open-source base | Authentication / secret material | Trademark and terms questions | Engineering status | Decision |
|---|---|---|---|---|---|---|
| CarLife | USB, Wi-Fi | DriveBridge's own GPL-3.0 engine (HeadSwap Desktop lineage) | Inherited engine embeds authentication material attributed in its comments to Baidu CarLife 8.6.7 | Baidu trademark in UI text | Shipping under provisional rule 3 exception (2026-12-11) | Counsel review OPEN |
| Android Auto | USB, wireless, LAN ×2 | AARE (GPL-3.0), aasdk protocol definitions (GPL-3.0) | Head units expect a phone identity certificate chain. The port's way of obtaining one was removed (audit finding 1). No lawful source identified yet | Google trademark; Android Auto terms | **BLOCKED pending PX-04 feasibility** | OPEN |
| CarPlay | Wireless, USB | CarDeck (MIT); Apple public trust fixtures (APSL-2.0) | Phone role verifies the accessory; whether any Apple-only secret is required on the phone side is to be confirmed in PX-05 | Apple trademarks; presenting a non-Apple device as an iPhone | OPEN — legal sign-off needed before PX-05 | OPEN |
| HiCar | Wireless, USB | None known | HSD depends on a native authentication library (`libhsd_hicar_auth`) | Huawei trademark and terms | **BLOCKED** unless a method without proprietary material is found | OPEN |
| Carbit / Car-Link | USB, Wi-Fi | None known | Unknown; HSD notes a head unit reporting `license not found` | Vendor licensing | OPEN — PX-06 feasibility | OPEN |
| WeLink | USB | None known | Unknown | Vendor licensing | OPEN — PX-06 feasibility | OPEN |
| Erya | USB, Wi-Fi | None known | Unknown | Vendor licensing | OPEN — PX-06 feasibility | OPEN |
| ICCOA | USB, AP, direct | Published standard availability to be checked | Unknown | Standard licensing terms | OPEN — PX-06 feasibility | OPEN |

## Questions for counsel

1. May DriveBridge interoperate with each listed protocol by independent implementation (clean-room) in your jurisdiction and in target markets?
2. May public trust certificates (Google Automotive Link root, Apple accessory CAs) be bundled as verification anchors?
3. Under what wording may DriveBridge name each protocol and trademark in its UI and documentation?
4. Does presenting the phone to a head unit as a CarPlay-capable device create liability beyond trademark use?

## Rules that hold regardless of the answers

No extracted or third-party-distributed private keys, no authentication libraries from other applications, no code from unlicensed binaries ([CLEAN_ROOM.md](CLEAN_ROOM.md)). A protocol that cannot work within these rules remains BLOCKED and is reported as unsupported.
