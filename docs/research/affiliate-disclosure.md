# Disclosure rules for automatically inserted affiliate links (EU / NL / US)

Research for [#363](https://github.com/Cereal-Automation/desktop-client/issues/363), part of map [#361](https://github.com/Cereal-Automation/desktop-client/issues/361).
Researched 2026-12-19. **This is not legal advice.** Every line marked *(interpretation)* is our reading of
rules written for influencers, publishers and websites, applied to a desktop app that rewrites links. No regulator
has ruled on that exact situation. Get a lawyer to check before launch.

## The situation

The Cereal client rewrites merchant URLs in outgoing notifications (Discord webhook, Telegram, email, desktop
notification, the confirmation URL) into affiliate links that earn Cereal a commission. The user's own script
picked the product; Cereal does not recommend it. Some notifications go to Discord channels or Telegram groups
that other people read, so the audience is not always just the user.

## Answer in short

| Question | Answer |
|---|---|
| Where must disclosure appear? | **In each message that carries a rewritten link, next to the link**, plus a fuller explanation in the app (settings), terms and store/download page. A disclosure only in the terms is not enough under either the EU or the FTC reading. |
| Wording | Plain words saying Cereal earns money: e.g. "Cereal may earn a commission if you buy through this link." Avoid "affiliate link" or a bare tag/hashtag on its own. In Dutch: "Cereal kan commissie ontvangen bij aankoop via deze link." |
| Consent / opt-out? | US: no consent needed, disclosure is the obligation. EU: per the EDPB, tracking links fall under ePrivacy Art. 5(3), which needs consent unless an exemption applies, and an affiliate tag is not strictly necessary. Safest: **opt-in** for EU users. The UCPD itself asks for disclosure, not consent; the minimum is a clearly shown on/off toggle. *(interpretation)* |
| Programs | Amazon Associates **forbids** Special Links in client-side software (only approved mobile apps) and requires its own disclosure sentence. Every program's terms must be checked before it goes on the server list. |

## EU: Unfair Commercial Practices Directive (UCPD)

- **Art. 7(2)**: it is a misleading omission to fail "to identify the commercial intent of the commercial
  practice if not already apparent from the context."
  Source: Directive 2005/29/EC, <https://eur-lex.europa.eu/eli/dir/2005/29/oj>.
- **Annex I point 22** (always unfair): falsely creating the impression that the trader is not acting for
  purposes of its trade. Annex I point 11: paid content presented as editorial content without making it clear.
- **Commission guidance on the UCPD (2021/C 526/01)**, §4.2.6 (influencer marketing) lists "affiliate content"
  among endorsement types and counts a "percentage from affiliate links" as consideration that makes the content
  commercial. It requires that "all commercial communications must be clearly indicated as such, unless already
  apparent from the context", and that each commercial communication is labelled "individually ... as it reaches
  consumers". A disclosure hidden behind "read more" or at the end of a long disclaimer is insufficient.
  Source: <https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX:52021XC1229(05)>.

**Applied to Cereal** *(interpretation)*: rewriting a link so Cereal earns on the sale is a B2C commercial practice
"directly connected with the promotion, sale or supply" of a product (UCPD Art. 2(d)). The commercial intent is
not apparent from a notification that looks like neutral script output. The weaker point for regulators is that
Cereal does not endorse the product; the user picked it. That lowers the risk of a "misleading endorsement"
finding but does not remove the Art. 7(2) duty to show the commercial intent. Per-message labelling follows the
Commission's "as it reaches consumers" line, especially when the message lands in a shared Discord/Telegram
channel whose readers never saw Cereal's terms.

## Netherlands: ACM and the Reclamecode

- **ACM Leidraad Bescherming online consument** (version May 2024, ch. 5–6). Ch. 6: advertising exists when an
  influencer receives any compensation, explicitly including "affiliated links". Advertising "moet als zodanig
  herkenbaar zijn"; it must be "direct zichtbaar" that it is advertising; a mere tag of the company is not enough.
  Ch. 5.1: it must be clear that content is sponsored and who pays. Both the influencer and the company that uses
  them are responsible. The ACM enforces this as an unfair commercial practice (Dutch transposition of the UCPD,
  BW 6:193a ff.).
  Source: <https://www.acm.nl/system/files/documents/leidraad-bescherming-online-consument-2024.pdf>.
- **Reclamecode Social Media & Influencer Marketing (RSM, 2022)**: self-regulation enforced by the Reclame Code
  Commissie. Accepted labels: `#ad`, `#reclame`, `#advertentie`, `#spon`, or "in samenwerking met [merk]", placed in
  or directly under the post. Written for distributors of social media content, so it applies to Cereal only by
  analogy *(interpretation)*.
  Source: <https://ddma.nl/download/13057>, <https://www.reclamecode.nl/nrc/advertising-code-for-social-media-influencer-marketing-rsm-2019/?lang=en>.

No ACM guidance was found that addresses software that rewrites links; the influencer chapter is the closest.

## EU: e-Commerce Directive

Art. 6(a) Directive 2000/31/EC (NL: BW 3:15e): a commercial communication forming part of an information society
service must be "clearly identifiable as such". Whether a script notification with a rewritten link is a
"commercial communication" is open *(interpretation)*; per-message labelling satisfies it either way.
Source: <https://eur-lex.europa.eu/eli/dir/2000/31/oj>.

## EU: Digital Services Act

Art. 26 DSA (advertising transparency) applies to **online platforms**, i.e. hosting services that disseminate
information to the public on a recipient's request (Art. 3(i)). The Cereal client is not a hosting service or
online platform, so Art. 26 does not apply to the client *(interpretation)*. Discord and Telegram are platforms,
but the ad-label duty sits with them for ads they present, not with a webhook sender.
Source: Regulation (EU) 2022/2065, <https://eur-lex.europa.eu/eli/reg/2022/2065/oj>.

## EU: ePrivacy Art. 5(3) and GDPR — tracking parameters

- **EDPB Guidelines 2/2023 on the technical scope of Art. 5(3) ePrivacy Directive** (v2.0, adopted 7 Oct 2024),
  §3.1 "URL and pixel tracking":
  - ¶49 names affiliate marketing explicitly: e-commerce sites "provide tracked links to partners ... so that the
    e-commerce website knows which of their partners is responsible for a sale and pay a commission".
  - ¶50: tracking links distributed "through any kind of text messaging systems" are stored on the terminal, so
    "Article 5(3) ePD is applicable".
  - ¶51: adding tracking information to a URL is an instruction to the device to send it back, i.e. "gaining of
    access".
  - ¶56: applicability does not automatically mean consent; exemptions must be checked.
  Source: <https://www.edpb.europa.eu/system/files/2024-10/edpb_guidelines_202302_technical_scope_art_53_eprivacydirective_v2_en_0.pdf>.
- **Art. 5(3) ePrivacy Directive** (NL: Telecommunicatiewet art. 11.7a): storage/access needs consent unless
  strictly necessary for a service explicitly requested by the user. Earning a commission is not strictly
  necessary for delivering the notification, so the exemption does not fit.
  Source: Directive 2002/58/EC, <https://eur-lex.europa.eu/eli/dir/2002/58/oj>.

**Applied to Cereal** *(interpretation, contested)*: the EDPB reading puts Cereal's rewriting inside Art. 5(3),
which points to **prior consent** for EU users. EDPB guidelines are not binding law, and the reading is disputed
(the affiliate tag identifies Cereal, not the user). The merchant/network's own cookie on click is their consent
problem, not Cereal's. **GDPR**: if we add a per-user or per-install sub-ID (for attribution, see #361 "revenue
reporting"), that ID is pseudonymous personal data sent to a third party: name it in the privacy notice and pick a
lawful basis; a constant, non-user-specific tag avoids this.

## US: FTC

- **16 CFR §255.5** (Endorsement Guides, revised 2023): a connection between endorser and seller that the audience
  would not reasonably expect "must be disclosed clearly and conspicuously". Example 11: a blogger earning a
  portion of sales through affiliate links "should clearly and conspicuously disclose the compensation".
  Source: <https://www.law.cornell.edu/cfr/text/16/255.5>.
- **16 CFR §255.0(f)**: "clear and conspicuous" means "difficult to miss" and "easily understandable by ordinary
  consumers"; in interactive electronic media the disclosure "should be unavoidable".
  Source: <https://www.law.cornell.edu/cfr/text/16/255.0>.
- **FTC "Endorsement Guides: What People Are Asking"**: put the disclosure close to the link; a disclosure apart
  from the link may not be connected by readers; a single disclosure on a home page or behind a "DISCLOSURE" link
  is not enough; "affiliate link" alone may not be understood; example wording "I get commissions for purchases
  made through links in this post"; "paid link" is acceptable next to the link. It is not a safe harbor.
  Source: <https://www.ftc.gov/business-guidance/resources/ftcs-endorsement-guides-what-people-are-asking>.

**Applied to Cereal** *(interpretation)*: the Endorsement Guides target endorsements, and Cereal does not express an
opinion about the product, so they may not strictly apply. FTC Act §5 (deception by omission of a material fact)
still does, and the Guides are the FTC's yardstick for affiliate disclosure. Following them (per-message
disclosure, plain wording) is the low-risk path. US law requires **no consent or opt-out** for this.

## Affiliate programs

- **Amazon Associates** — Program Policies, Participation Requirements §5: Special Links may not be used in "any
  client-side software application" (e.g. browser extensions), except Approved Mobile Applications. §4: email only
  if solicited; §4(q) no opening Amazon pages without a click on a Special Link; §4(u) no purchases through Special
  Links for yourself or others. Operating Agreement §5 requires the statement "As an Amazon Associate I earn from
  qualifying purchases."
  Sources: <https://affiliate-program.amazon.com/help/operating/policies>, <https://affiliate-program.amazon.com/help/operating/agreement>.
  → **Amazon is excluded** for a desktop client unless Amazon approves it in writing.
- **Chrome Web Store Affiliate Ads policy** (not binding on us; the closest industry rule for client software that
  inserts affiliate links): the program must be described prominently in the listing, in the UI and before
  install; user action is required before each affiliate code/link/cookie; only allowed with "a direct and
  transparent user benefit". Source: <https://developer.chrome.com/docs/webstore/program-policies/affiliate-ads>.
- **Not checked**: Awin, CJ, Rakuten, Impact, eBay Partner Network, Bol.com. Each network's terms must be checked
  for software/toolbar, email and "own purchases" clauses before a merchant goes on the server list.

## Recommendations for the spec (#361)

1. **Per message, next to the link**: a short line in every outgoing message that carries a rewritten link
   (Discord embed footer/field, Telegram/email line under the link, desktop notification text). Wording:
   EN "Cereal may earn a commission on purchases through this link." / NL "Cereal kan commissie ontvangen bij
   aankoop via deze link." Not just "affiliate link" or `#ad`.
2. **Everywhere else too**: settings screen, terms, privacy notice, download/store page — fuller explanation.
3. **Setting**: a visible toggle to turn rewriting off. For EU users, the safest reading of ePrivacy (EDPB 2/2023)
   is opt-in consent before the first rewrite; a lawyer should decide between opt-in and opt-out.
4. **Don't overwrite** a URL that already carries someone else's affiliate tag (avoids the "commission hijacking"
   pattern; Chrome policy's "user benefit" test).
5. **No per-user sub-IDs** unless the privacy notice covers them.
6. **Program terms gate the server list**: exclude Amazon; check every other program's software/email clauses.
7. Rewritten links in confirmation flows that lead to automated purchases may hit "own purchases" bans
   (Amazon §4(u)); check per program.

## Open questions

- Whether the ACM or an EU DPA would treat a constant referrer tag as "gaining access" under Art. 5(3) — no
  decision found.
- Whether the US Endorsement Guides apply to non-endorsing link rewriting — no FTC case found.
- The Commission's proposed Digital Fairness Act may add rules here; not checked.
