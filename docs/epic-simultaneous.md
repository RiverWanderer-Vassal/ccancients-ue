# Simultaneous Epic ordering (EPIC_SIM)

Mark, 22 Nov 2026 ("can epic ordering be independent/simultaneous - with allowance made for unpicking/re-allocating
orders where need be", and the follow-ups on boundary hexes and attached leaders). New Epic games from 0.1.136 (start
option `EPIC_SIM`, with `EPIC_SEQ`); saved games replay as they were played. Engine: `Epic.sim`, `Epic.finishable`,
`Epic.orderTargets`, `Epic.switchTargets`, `Epic.leaderAfter`, `Epic.earlyInitiative`, `Orders.spare*`; interface:
`BoardCanvas.simOrderClick`, `BoardCanvas.spareClick`, `ClickChoices`; tests: `engine/test/ccaue/engine/EpicSimCheck`,
`harness/ccaue/ui/ClickPlay` with `-Dccaue.opts=EPIC_SEQ,EPIC_SIM`.

## Ordering
- Once the Overall Commander has played his cards, every Field General with a card orders his units at the same time,
  in any order. Each order counts against the card it is given under.
- Each card has its own **Done** ("Done: <card> (<general>)"), pressed by its Field General or by the Overall Commander
  (for an absent general). Ordering ends when every card is done. A card that orders by itself (Clash of Shields,
  Darken the Sky, Rally, I Am Spartacus, an Army card shared out) has no Done of its own.
- A click on a unit with no order orders it under the clicker's own card at once. If only another card, or several,
  could take it, a menu names them.
- A click on an ordered unit or leader offers **Take back the order** and **Move the order to <card>** for each card
  with room (a boundary hex), as the cards allow. Taking an order back from a card that is done leaves the card done,
  with an order to spare; another general may still use it (the menu offers it).
- A unit with an attached leader offers: **Order the unit** (the leader goes with it), **Order the leader alone** (he
  detaches: a card with the helmet), or **Order both** (two orders). With one choice it is made at once.
- Two generals clicking the same unit at the same moment: the first click wins; the second finds the unit already
  ordered and changes nothing. There is no automatic re-arranging of orders (Mark: "maybe simpler is better").

## Field General's Initiative (EP3 games)
- A Field General given no card rolls his die at once, beside the ordering ("⚄ Left: roll for Initiative" or "No roll"),
  each for himself and in any order. A result that needs a unit (order, retreat, loss) is answered before the ordering
  goes on. The first click on a boundary unit wins, as above.
- Any still to roll when the last card is done roll together, each his own die.

## Spare orders (CCN UE's LATE_ORDERS spec, Mark's rulings of 18 Nov 2026, unchanged; with the Ancients leaders)
- An order a card left unused may be given in the movement phase, and in the combat phase until the first battle
  (which opens movement again). The movement and combat phases do not end by themselves while one could be given.
- An order is taken back (the unit picked up, then Take back) while nothing in its chain has moved: the unit and its
  attached leader. Initiative orders are never taken back.
- **CCA leaders:** an attached leader may be given a spare order to detach while his unit has not moved, from a card with
  the helmet; a unit and its leader may each take one ("Spare orders for both"). Taking the leader's order back puts him
  back with his unit.
- Not with cards whose orders are not counted one by one: Clash of Shields, Darken the Sky, Rally, I Am Spartacus, Line
  Command, the Leadership cards, Counter Attack, an Army card shared out; nor a card played for its one-unit
  alternative.
