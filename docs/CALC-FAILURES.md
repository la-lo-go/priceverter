# Calculator: failure list

This list comes BEFORE the code. Each item has a defined result. The E2E test `CalcE2ETest` uses this list.

Scope: the currency calculator. A swipe up on the live camera opens it. It converts a typed amount between the two currencies of the camera. The main use is to bargain: the user types an offer in either currency.

## Terms

- **Pair**: the prices currency and the home currency of the camera.
- **Order**: which currency of the pair is on the top line of the calculator. The calculator saves the order.
- **Typed line**: the line that the keys change. At the start it is the top line.
- **Amount**: the expression on the typed line.
- **Result**: the amount converted to the currency of the other line.

## Open and close (O)

| # | Failure | Result |
|---|---|---|
| O1 | The user swipes up on the live camera. | The calculator slides up in less than 300 ms. The analysis stops while the calculator shows. When the calculator is fully open, the camera is unbound: no preview and no frames. |
| O2 | The user swipes down, sideways, or up slowly for less than a third of the screen. | The calculator does not open. A tap on a chip still works. |
| O11 | A fast swipe: most of the move comes with the up event, and the drag speed can read 0. | The swipe uses the down point and the last point, the up point too. A move of more than a third of the screen from the start changes the state; a fling (more than 1000 px/s) goes its way; a shorter move goes back. No move is lost. |
| O3 | A photo is shown, or a picker is open. | A swipe up does nothing. |
| O4 | TalkBack is on, or the user cannot swipe. | The handle under the shutter is a 48 dp button "Open calculator" (tag `calc_open`). |
| O5 | The user taps the camera key (tag `calc_close`, second key of the first key row) or presses Back. | The calculator slides down. The camera binds again as soon as the calculator moves, then the analysis starts again. |
| O6 | The user closes and opens the calculator again. | The amount is the same. |
| O7 | The animation scale is 0. | The calculator shows and hides with no animation. |
| O10 | The calculator shows the same handle as the camera, in the middle of its top row (tag `calc_handle`). | It tells the user to swipe down. A tap on it goes back to the camera. |
| O9 | The user taps the settings button in the top start corner (tag `calc_settings`). | Settings open. Back returns to the open calculator. |
| O8 | The user swipes down on the open calculator. | The calculator follows the finger. A move of more than a third of the screen, or a fling, closes it. A shorter move keeps it open. |

## Pair and order (C)

| # | Failure | Result |
|---|---|---|
| C1 | First open. | The top line has the prices currency of the camera. The bottom line has the home currency. |
| C2 | The user taps swap in the calculator. | The order changes and is saved. The camera pair does not change. |
| C3 | The user changes the pair on the camera (picker, swap, detection). | The calculator shows the new pair in the saved order. |
| C4 | The user picks a currency on a side of the calculator. | The camera pair changes on the same side: the prices side or the home side. |
| C5 | The user picks the currency of the other side. | The row is disabled, as in the camera picker. The two sides are never equal. |
| C6 | The prices currency is Auto (detected). | The calculator uses the currency that the camera shows. The picker of the prices side has the "Auto" row. |
| C7 | A currency has no rate. | The result shows "?". No crash. |
| C8 | The rates are not loaded yet. | The result shows "?". It updates when the rates load. |

## Typed line (T)

| # | Failure | Result |
|---|---|---|
| T1 | "Tap a line to type in it" is on. The user taps the other line. | The keys change that line now. Its amount is the value it showed, rounded to the decimals of its currency. |
| T2 | The user taps the two lines in turn with no edit. | The first amount comes back exactly (as S2). |
| T3 | The setting is off. | A tap on a line does nothing. |
| T4 | The user taps the typed line. | Nothing changes. |
| T5 | TalkBack is on. | The other line has the action "Type in <code>". The typed line has a dot before its code. |

## Large currency (B)

| # | Failure | Result |
|---|---|---|
| B1 | "Large currency" is "Typed". | The typed line is large (up to 64 sp). The other line is small (up to 36 sp). |
| B2 | "Large currency" is "Prices" or "Home". | The line with that currency is large, in every order and on every typed line. |
| B3 | The two lines have the same code. | Not possible (C5). |
| B4 | The large line changes. | The size changes at once. No size animation: it clipped the last line. |
| B5 | "Size of the small amount" is Normal, Small or Tiny. | The small line goes up to 36, 24 or 16 sp. Tiny keeps the second price readable but out of the way while the user bargains. |

## Start view (V)

| # | Failure | Result |
|---|---|---|
| V1 | "Open the app on" is "Camera" (the default). | A cold start shows the camera. |
| V2 | It is "Calculator". | A cold start shows the open calculator, with no slide. |
| V3 | It is "Last used". | A cold start shows the view that was open when the app went away. |
| V4 | The user comes back from Settings. | The camera shows, as before. The start view applies only to a cold start. |

## Swap (S)

The calculator has no lock: the user can type in either line, so a swap always moves the values (removed after a review with the user).

| # | Failure | Result |
|---|---|---|
| S1 | The user taps swap. | The typed line stays on its place. Its new amount is the old result, rounded to the decimals of its currency. The other line shows about the old amount. |
| S2 | The user taps swap two times with no edit. | The amount is the first amount again, exactly. No rounding drift. An edit clears this memory. |
| S4 | The old result is empty, "?" or an error. | The amount does not change. |
| S5 | The process dies. | The order is saved. The amount is saved in the screen state. |

## Keys (K)

| # | Failure | Result |
|---|---|---|
| K1 | The amount is "0" and the user types a digit. | The digit replaces the 0. |
| K2 | The user types a decimal point two times in one number. | The second point is ignored. |
| K3 | The user types a point with no digit before it. | The amount gets "0.". |
| K4 | The user types an operator after an operator. | The new operator replaces the old one. |
| K5 | The user types an operator first. | Only "−" is accepted. It makes a negative number. |
| K6 | The user types ×10ˣ with no number before it. | The key is ignored. |
| K7 | The user types ×10ˣ two times in one number. | The second key is ignored. |
| K8 | The user types "−" just after ×10ˣ. | The exponent is negative. |
| K11 | The amount is longer than 40 characters. | The next key is ignored. |
| K12 | The user taps delete. | The last character goes. On an empty amount, it does nothing. ×10ˣ goes as one key. |
| K13 | The user taps AC. | The amount is empty. The result is 0. |
| K14 | The amount ends with an operator or ×10ˣ. | The result uses the amount without that end. |
| K15 | A division by zero, an overflow or a too large exponent. | The result shows "Error" (tag `calc_result`). No crash. |
| K16 | The device uses a comma as decimal sign. | The keys and the lines show the comma. Inside, the amount uses a point. |
| K17 | The user taps keys very fast. | Each tap adds one key. The result follows. |
| K18 | The keypad has 20 places for 21 keys. | The "000" key is removed. ×10³ does the same work. |
| K19 | The user taps "=". | The amount becomes its value, with up to 12 significant digits: "12×3" becomes "36". The "= value" line goes. |
| K20 | The user taps "=" with no operator, on an empty amount or on an error. | Nothing changes. |

## Format of the numbers (F)

The calculator has no fractions and no format key. They do not help to bargain (removed after a review with the user).

| # | Failure | Result |
|---|---|---|
| F1 | Decimal format. | The result has the decimals of its currency (JPY 0, EUR 2) and a group separator. |
| F2 | "Automatic powers of 10" is on and the value is 10 000 000 or more. | The value shows as "1.5×10⁷". |
| F6 | The value is 0 or negative. | The format works the same. The sign is "−". |
| F7 | "Automatic powers of 10" is off. | Only the decimal format shows. |
| F8 | The number is too long for the line. | The text gets smaller, down to 24 sp. Then it is cut at the start. |

## Look and feel (L)

| # | Failure | Result |
|---|---|---|
| L1 | Light or dark theme. | The colors come from the Material 3 color scheme: digits on surface containers, operators on secondary containers, AC on the tertiary container. |
| L2 | A key is pressed. | The key changes its shape (Material 3 Expressive) and gives a short haptic tap. |
| L3 | The user taps swap. | The swap icon turns a half turn. The top value moves down and the bottom value moves up: they change places. |
| L4 | The font scale is 2. | The keys keep their size. The labels get smaller to fit. |
| L5 | The screen is short. | The keys share the free height. Each key is at least 48 dp high. |
| L7 | The other line can be tapped. | The line has no clip: no digit and no code is cut. |
| L6 | The two amounts. | The top line has its code above its number; the bottom line has its code below. The two numbers are 12 dp apart, with no line between them. The two amounts are in the middle of the free space. |
| L8 | The key order. | Row 1: AC, camera, ×10ˣ, ÷. Rows 2 to 4: digits with ×, −, +. Row 5: point, 0, delete, =. The last column is ÷, ×, −, +, = from top to bottom. |
| L9 | A currency name starts with a small letter in the device language ("yuan chino"). | The first letter is a capital letter: "Yuan chino". Also in the picker. |

## Price to calculator (P)

| # | Failure | Result |
|---|---|---|
| P1 | The user holds a price (chip or dot) on the live camera or on the photo. | A short haptic. The calculator opens with the amount of the price on the line of its currency. The other line shows the conversion. |
| P2 | The price currency is the home currency. | The amount goes on the home line. |
| P3 | The price currency is known and is not in the pair. | The prices currency of the camera becomes the price currency, then the calculator opens. |
| P4 | The price currency is not clear ("?"). | The amount goes on the prices line. |
| P5 | The user taps the price (no hold). | Same as before: lock, select or popup. The calculator does not open. |
| P6 | A hold on a price on the photo. | The hold does not hide the overlay (C10-3 is only for a hold on the photo, not on a price). |
| P7 | The photo panel shows a price. | The panel has a "Bargain" button (tag `panel_bargain`). It does the same as P1. The panel keeps its height. |
| P8 | The calculator opens over the photo. | A swipe down, Back or the camera key closes it. The photo is still there. |
| P9 | TalkBack is on. | The price has the long-press action "Bargain in calculator". |
| P10 | The amount has more than 40 characters. | The amount is cut to 40 characters. No crash. |
| P11 | The live prices change order or leave during the hold. | The hold keeps its own price: each price node has the price id as its key. |
| P12 | The calculator is closed with a swipe while it still opens over the photo. | The swipe ends normally: the calculator is closed, Back retakes the photo. The swipe stays on while a drag or an open calculator lives. |

## Show to the seller (W)

| # | Failure | Result |
|---|---|---|
| W1 | The user taps the show button (tag `calc_show`, top end corner). | A full screen opens with a short scale and fade. It shows the amount in the prices currency, in the currency format ("CN¥1,280"), as large as it fits, and the currency name. |
| W2 | The typed line is the home line. | The full screen shows the converted value in the prices currency. |
| W3 | The value is an error, "?" or empty. | The show button is disabled. |
| W4 | The full screen is open. | The screen stays on. The brightness is at maximum. Both go back to before when it closes. |
| W5 | The user taps "Turn" (tag `show_turn`). | The amount and the name turn 180°, so a person on the other side can read them. A second tap turns them back. The buttons do not turn. |
| W6 | The user taps "Close" (tag `show_close`) or presses Back. | The full screen closes. The calculator stays open. |
| W7 | A very long number. | The text gets smaller, down to 32 sp. It stays on one line. |
| W8 | The seller drags a finger on the full screen. | Nothing moves. The calculator under it does not move or close: the calculator swipe is off while the full screen shows. The full screen does not take the finger moves, so a finger tap on Turn or Close still works (a small move between down and up must not cancel the tap). |

## Bank or card fee (E)

| # | Failure | Result |
|---|---|---|
| E1 | The fee is 0 or empty (the default). | No change anywhere. |
| E2 | The fee is 2 %. | Every value in the home currency is 2 % higher: the chips, the dots, the photo panel and the calculator. The calculator shows "+2 %" after the home code (tag `calc_fee`). |
| E3 | The typed line is the home line. | The prices value is the home amount divided by 1.02, so the two lines always agree. |
| E4 | Two swaps with no edit. | The first amount comes back exactly (S2). |
| E5 | The user types a negative fee, more than 20 or text. | The value cannot be saved. |
| E6 | The device uses a comma as decimal sign. | "1,5" is 1.5 %. |
| E7 | The fee changes. | The shown prices and the calculator update at once. |
| E8 | The price is already in the home currency. | No fee: the fee is only for payments in another currency. The camera and the calculator show the same value. |

## Zero (Z)

| # | Failure | Result |
|---|---|---|
| Z1 | The amount is empty or 0, and the rates are not loaded or a rate is missing. | The other line shows 0, not "?". Zero is zero in every currency. |

## Bargain mode (M)

The bargain tools show only in bargain mode, so the plain calculator has no extra buttons (changed after a review with the user).

| # | Failure | Result |
|---|---|---|
| M1 | The user taps the handshake toggle in the top start corner (tag `calc_bargain_mode`). | Bargain mode turns on or off. The choice is saved. Off: no discounts and no offers line. |
| M2 | Bargain mode is on and the user taps "=". | "=" works as before (K19) and saves the seller value as the next offer (H1). |
| M3 | Bargain mode is off and the user taps "=". | No offer is saved. |
| M4 | TalkBack is on. | The toggle is "Bargain mode", on or off. |

## Discounts (D)

| # | Failure | Result |
|---|---|---|
| D1 | Bargain mode is on and the user types a plain price (no operator) larger than 0. | A row of chips shows just under the two amounts: −5 %, −10 %, −20 %, −30 % (tags `calc_disc_5` to `calc_disc_30`). |
| D2 | The user taps a chip. | The typed amount becomes the price less that percent, rounded to the decimals of its currency: 300 and −20 % gives 240; 10.10 and −5 % gives 9.60 (decimal rounding, not binary). The swap memory is cleared. |
| D3 | The amount is empty, 0, an expression or an error. | No chips. |
| D4 | The user taps a chip two times. | Each tap takes the percent from the new amount (300, 240, 192). |
| D5 | A large font makes the chips wider than the screen. | The chips scroll sideways. No chip is cut. |

## Bargain history (H)

| # | Failure | Result |
|---|---|---|
| H1 | Bargain mode is on and the user taps "=". | The seller value (the amount in the prices currency, W1, W2), rounded to its currency, goes to the end of the current bargain. The same value two times in a row is saved once. A value of 0 or no value is not saved. |
| H2 | The bargain has offers. | One light line under the amounts: "300 ↓180 ↑250 +39 %". Each step has its arrow; down is in the primary color, up in the error color. The last offer is bold. Only the last step has its change in percent (tag `offer_change`). |
| H3 | The user taps an offer (tag `offer_<index>`). | Its amount goes on the prices line. An offer in another currency than the prices currency cannot be tapped. |
| H4 | The user taps "New bargain" (tag `calc_bargain_new`) at the top of the history sheet. | The current bargain goes to the past bargains. The offers line shows the hint again. |
| H5 | The prices currency changed since the first offer. | The next offer starts a new bargain. The old one goes to the past bargains. The old offers keep the decimals of their own currency. |
| H6 | The user taps the small history button at the end of the offers line (tag `calc_bargain_history`). | A sheet opens. The current bargain is a card (tag `bargain_now`): its last offer large, the offers before it small, the total change and a chart. The past bargains are short rows (tags `bargain_item_<index>`), newest first: date, first and last offer, total change, small chart. A chart shows only for 2 offers or more. |
| H7 | There is no bargain. | The offers line shows the hint (tag `bargain_hint`). The sheet says that there is no bargain yet (tag `bargain_none`). |
| H8 | More than 30 past bargains. | The oldest go. |
| H9 | The app stops or the process dies. | The current bargain and the past bargains are saved. |
| H10 | The stored text is broken: no offer, NaN, Infinity, a wrong code. | The broken bargain is ignored. No crash. |
| H11 | Many offers. | The line scrolls sideways and shows the newest offer. |
| H12 | A change rounds to 0 %. | It shows "0 %", in the plain text color. |
| H13 | A whole amount larger than 2 147 483 647 (VND, IDR). | It shows no decimals. |

## Layout (L10)

| # | Failure | Result |
|---|---|---|
| L10 | A small screen (360 × 640 dp) in bargain mode. | The bar under the amounts is measured first. The two amounts take the space that is left and get smaller (B1). Nothing is cut. |
| L11 | An amount is longer than 40 characters after a discount, "=" or a swap. | The amount is written with ×10ˣ, so the keys still work. The value stays correct. |
