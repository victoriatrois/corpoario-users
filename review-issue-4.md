<!-- reviewed-commit: afa1153bb8c82ad9c4f7917e4122ca0e44582b12 -->

This review applies the human code review principles of prioritising correctness and contracts, staying within the diff, and focusing on actionable feedback. It covers issue #4 and the uncommitted changes on `i4/provision-artist-account` against `origin/HEAD`. The working tree also contains unfinished login work for #5.

## Summary

**Grade: C. Request changes.** Provisioning and role-elevation safeguards have useful coverage, but administrative access is not yet demonstrated, and the controlled deployment of the privileged endpoint needs an enforceable plan. The test suite fails. There are 3 notes. `mvn test` ran 45 tests: 4 failures and 2 errors; one error is in the unfinished #5 login test.

## What works well

- The partial unique index prevents two `ARTIST` accounts even if setup requests race; the concurrent setup test exercises the one-success outcome.
- An existing email is not promoted: the setup service inserts a new account and maps the email uniqueness violation to 409.
- The setup request redacts both token and password in `toString`, and the account stores a BCrypt hash rather than plaintext.
- A missing configured token and an existing artist both close setup, and the tests check these paths without exposing the configured token.

## Notes, highest level first

**1. Make the controlled provisioning boundary enforceable (worth a look)**

- [`ArtistSetupResource`](src/main/java/br/com/corpoario/users/resource/ArtistSetupResource.java) exposes a privileged HTTP endpoint, and [`ArtistSetupService`](src/main/java/br/com/corpoario/users/service/ArtistSetupService.java) accepts any configured nonempty token without rate limiting. The README recommends restricting access to a private network, but the repository does not enforce that restriction. Until setup closes, anyone who reaches the endpoint and obtains or guesses the token can create the artist account; this needs a concrete operational boundary to satisfy the controlled-flow criterion.
- Could we establish and document an enforced deployment control, such as a private ingress with TLS and rate limiting, and verify it in the target environment? If deployment controls are outside this repository, could we explicitly track them as a prerequisite to enabling the token rather than presenting the recommendation as a completed safeguard?

**2. Verify artist administrative access (worth a look)**

- [`ArtistSetupResourceTest`](src/test/java/br/com/corpoario/users/resource/ArtistSetupResourceTest.java) verifies the stored `ARTIST` role but does not exercise authentication or an administrative resource. The unfinished [`LoginService`](src/main/java/br/com/corpoario/users/service/LoginService.java) does not put the account role in JWT `groups`, so this diff does not yet demonstrate that the provisioned artist can access an artist-only resource or that a customer is denied.
- Could we complete this acceptance criterion after #5 supplies signed role-bearing tokens, with an end-to-end test for both artist access and customer denial? If #4 is intentionally delivered first, could we explicitly track that dependency and defer its acceptance until the test exists?

**3. Restore the failing tests and keep their inputs consistent (worth a look)**

- The email fixture changes mix `client` with `cliente` and `artist` with `artista`. For example, [`shouldNotElevateAnExistingCustomerAccount`](src/test/java/br/com/corpoario/users/resource/ArtistSetupResourceTest.java) registers `client@example.com` but attempts setup with `Client@Example.com`, so the test receives 201 rather than 409 and no longer exercises a duplicate. Four assertion failures and one `NoSuchElementException` in the full run have this fixture mismatch.
- Could we make the inputs and expected values consistent across the affected artist, customer and persistence tests, retaining case and whitespace variations? The remaining login test error is separate: JWT verification has no configured verification key in this run. Could we keep that unfinished #5 work separate from this change or make its test self-contained before merging it?

The combined working-tree diff exceeds roughly 400 lines. Separating the unrelated login work from artist provisioning would make each change easier to review.

## Verdict

**Request changes.** Notes 1–3 need resolution or an explicit dependency decision before approval.
