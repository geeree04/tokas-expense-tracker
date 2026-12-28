# How well the category guess works

Saying nothing is right for phrases that nobody could know, such as a transfer. All
phrases are made up and by one author, so real notes can be harder.

## With words that it never saw

Trained with 2527 phrases, and tried with 276 new ones after everything was
chosen. Most of their words were kept out of the training on purpose, so this is the hard case.

| | Right | Wrong | Asks although it could know |
|---|---|---|---|
| Word list | 74 (27%) | 5 (2%) | 197 (71%) |
| Model | 112 (41%) | 15 (5%) | 149 (54%) |
| Word list, then the model | 118 (43%) | 18 (7%) | 140 (51%) |

## With the usual mix of words

The 2527 phrases for training, a fifth at a time: a model that learned from the other
four fifths guesses them. Here more words were seen before in another phrase. The settings
(strength 10, sure from 0.8) are the best ones here, when a wrong guess costs as much
as 3 right ones bring.

| | Right | Wrong | Asks although it could know |
|---|---|---|---|
| Word list, then the model | 1249 (49%) | 116 (5%) | 1162 (46%) |

## What it gets wrong

Among the new phrases:

- weekly food shopping: SHOPPING instead of FOOD
- sparkling water: BILLS instead of FOOD
- hot dog: OTHER instead of FOOD
- music app: GOING_OUT instead of BILLS
- wiper blades: SHOPPING instead of TRANSPORT
- car insurance inspection: BILLS instead of TRANSPORT
- printer: OTHER instead of SHOPPING
- rice cooker: FOOD instead of SHOPPING
- vacuum cleaner: OTHER instead of SHOPPING
- drill: TRANSPORT instead of SHOPPING
- trampoline park: TRANSPORT instead of GOING_OUT
- ballet: SHOPPING instead of GOING_OUT
- pilates: SHOPPING instead of OTHER
- ngo gift: SHOPPING instead of OTHER
- cat food: FOOD instead of OTHER
- driving licence photo: TRANSPORT instead of OTHER
- pos: OTHER instead of asking
- chose: SHOPPING instead of asking
