# How to help

Thank you. You can write in Bangla or English.

## Correct a land rule

1. Find it in `app/src/main/assets/content`: `terms.json`, `lists.json` or `deadlines.json`.
2. Open an issue or a pull request that says what is wrong and gives a **source**: a law, a circular, a government page, or your work as a lawyer or land officer. A rule without a source is not added.
3. In a pull request, also update `sources` and `checked`, and the `grade`: `A` for a law or official page, `B` for a good second-hand source, `C` when it is not confirmed.

`reviewed` may only become `true` after a Bangladeshi property lawyer has checked that entry.

## Improve the wording

Edit `tools/strings.txt`, then run `python3 tools/make_strings.py`. Do not edit the `strings.xml` files, because they are made from it. Use short, everyday sentences, the way you would speak to an older relative.

## Change the code

- Run `./gradlew :app:testDebugUnitTest` before you open a pull request.
- Please do not add the internet permission, analytics, ads or accounts.
- Every button needs a label for screen readers, a touch area of at least 48 dp, and must still work with 200% text.
- Never show something by colour alone.

## Keep papers private

Never put a photo, name or number from a real paper in an issue, a pull request or a test.
