<!-- Kept permanently (reviewer, 29 Dec 2026). Every new or changed screen is checked against it before it is called done.
The reviewer's text follows unchanged. After it: the regression checks this project keeps, and where each one is tested. -->

# NGO Manager — Premium Product Quality Standard and January 2027 Release Acceptance Checklist

**Target initial launch: 1 January 2027**

Following our previous reviews and the latest real-device recording of version 288, I am establishing the following quality requirements for the next build and all future development.

The application has made substantial progress. However, our objective is not simply to deliver a functioning application with accessibility support. Our objective is to deliver an internationally competitive, exceptionally polished, inclusive and reliable product.

Every future screen and feature must meet the following standards.

## 1. Current quality assessment

My provisional assessment:

- Visual appearance: 7.5/10.
- Design consistency: 8/10.
- Navigation and organization: 8/10.
- Screen-reader accessibility: 8.5/10.
- Large-font accessibility: 8.5/10.
- English and Dhivehi presentation: 8/10.
- Intelligent workflows: 8/10.
- Inventory experience: 7/10.
- Quiz experience: 6.5/10.
- Messaging experience: 6/10.
- Overall premium visual experience: 7/10.
- Overall product experience: approximately 7.5/10.

These are provisional reviewer assessments, not certification or a replacement for testing.

The initial launch should target at least 9/10 in the core user experience. Our long-term target should be 9.5/10 or higher.

Do not interpret a high average score as permission to release unresolved critical defects.

## 2. Mandatory foundation for every screen

Please maintain a permanent design and engineering acceptance checklist in the repository.

Every new or modified screen must be checked against it before being considered completed.

### Visual quality

- [ ] Clear visual hierarchy.
- [ ] Professional typography.
- [ ] Consistent spacing and margins.
- [ ] Meaningful, recognizable icons.
- [ ] Consistent corner shapes and component styling.
- [ ] Attractive, balanced use of colour.
- [ ] Clearly distinguishable primary and secondary actions.
- [ ] Appropriate presentation of destructive actions.
- [ ] No unnecessary full-width buttons.
- [ ] No excessive cards or decorative containers.
- [ ] No unnecessary blank space.
- [ ] No crowded arrangements.
- [ ] No unnecessary repetition of information.
- [ ] Professional loading, empty, success and error states.
- [ ] Excellent appearance in both light and dark themes.

Do not mechanically apply identical layouts to every screen.

A finance screen, chat screen, quiz screen and meeting screen should each be designed for their purpose while sharing the same NGO Manager identity.

### Accessibility

- [ ] All interactive elements have meaningful accessible names.
- [ ] Correct announcement of control roles and states.
- [ ] Logical screen-reader focus order.
- [ ] No unnecessary duplicate announcements.
- [ ] No inaccessible information conveyed only through colour.
- [ ] No inaccessible gesture-only operations.
- [ ] Accessible alternatives to drag-and-drop.
- [ ] Correct focus restoration after dialogs and navigation.
- [ ] Accessible validation and error messages.
- [ ] Clear announcements of important changes and successful actions.
- [ ] Complete independent operation with TalkBack.
- [ ] Complete independent operation with Jieshuo+.
- [ ] Appropriate touch-target sizes.
- [ ] Sufficient text and icon contrast.

Screen-reader support must be verified through real interaction, not merely by inspecting accessibility labels in the source code.

### Large-font and low-vision support

- [ ] All essential workflows tested at 200% text size.
- [ ] No hidden or truncated essential information.
- [ ] No overlapping text, controls or headers.
- [ ] Long titles remain readable.
- [ ] Long organisation names remain readable.
- [ ] Cards and buttons expand appropriately.
- [ ] Multi-column layouts adapt when space becomes insufficient.
- [ ] Dialog titles remain fully readable.
- [ ] Forms remain usable with the keyboard open.
- [ ] Navigation remains accessible.
- [ ] No unnecessary horizontal scrolling.

The very positive feedback from the owner's low-vision tester demonstrates that our approach is working.

Preserve the successful handling of long titles and Dhivehi text.

### Language and localization

- [ ] Complete English interface.
- [ ] Complete Dhivehi interface.
- [ ] Correct right-to-left layout.
- [ ] Correct mixed English and Dhivehi text rendering.
- [ ] Appropriate Thaana font sizing and readability.
- [ ] Correct date and time presentation.
- [ ] Correct singular and plural wording.
- [ ] Correct dynamic text formatting.
- [ ] No untranslated application-generated messages.
- [ ] Equal functionality in both languages.
- [ ] Professional exported documents in both languages.

User-entered English content within a Dhivehi interface should not automatically be classified as an untranslated application string.

## 3. Intelligent and intuitive workflows

Every feature should be designed around what the user is trying to accomplish.

Before finalizing a workflow, ask:

- Can unnecessary steps be removed?
- Can existing information be reused intelligently?
- Can the user understand this screen without training?
- Is the next appropriate action obvious?
- Are advanced settings shown only when needed?
- Can the user recover from a mistake?
- Can the user return without losing unfinished work?
- Does the workflow remain efficient with a screen reader?

### Mandatory workflow checklist

- [ ] No unnecessary repeated data entry.
- [ ] Sensible defaults.
- [ ] Context-sensitive actions.
- [ ] Relevant permissions respected.
- [ ] Clear distinction between drafts and saved records.
- [ ] Clear distinction between pending and approved records.
- [ ] Appropriate confirmation before consequential actions.
- [ ] Clear feedback after saving.
- [ ] Protection against duplicate submissions.
- [ ] Reliable handling of concurrent changes.
- [ ] Preservation of drafts where appropriate.
- [ ] Clear behavior when internet connectivity is interrupted.
- [ ] Safe cancellation without unintended data changes.

Sophisticated behind the scenes, simple in the user's hands.

## 4. Immediate priorities for the next build

Please address the following matters from the version 288 review in a meaningful development batch.

### Inventory

- [ ] Distinguish people with identical display names.
- [ ] Provide searchable person selection.
- [ ] Clearly identify the assets affected by an assignment.
- [ ] Improve custody and ownership terminology.
- [ ] Clarify dashboard statistics.
- [ ] Distinguish individual assets from stock quantities.
- [ ] Improve asset details and movement history.
- [ ] Support legitimate non-person storage locations.
- [ ] Prevent invalid or duplicated transfers.
- [ ] Verify server-side inventory permissions and quantity validation.

### Quizzes

- [ ] Replace unnecessarily long forms with organized configuration sections.
- [ ] Improve the multiple-choice question editor.
- [ ] Preserve useful bulk question-entry methods.
- [ ] Improve keyboard handling.
- [ ] Provide a clear preview before publication.
- [ ] Clearly distinguish scheduled, open and completed quizzes.
- [ ] Improve participant-facing screens.
- [ ] Verify answer confidentiality before publication.
- [ ] Verify submission limits and scoring integrity.
- [ ] Define and test how tied scores are handled.
- [ ] Verify scheduled opening and closing using trusted time.

### Messages

- [ ] Improve the conversation list.
- [ ] Improve individual and group conversation presentation.
- [ ] Improve message composition and keyboard handling.
- [ ] Clearly identify sending, sent and failed states.
- [ ] Provide predictable retry behavior.
- [ ] Improve unread-message indicators.
- [ ] Prefer meaningful display names.
- [ ] Investigate unnecessary exposure of sign-in email addresses.
- [ ] Verify individual and committee conversation permissions.
- [ ] Verify behavior after membership or access changes.
- [ ] Provide appropriate unwanted communication controls.

Advanced communication features may be delivered later, but the core messaging experience must be dependable and private.

### Annual reports

- [ ] Correct misleading wording when recorded activities exist but are not classified.
- [ ] Explain differences between imported rows, unique records and grouped activities.
- [ ] Improve activity-category management.
- [ ] Clearly distinguish draft and approved reports.
- [ ] Correct official PDF wording for unapproved reports.
- [ ] Ensure exported documents communicate their actual approval status.
- [ ] Preserve approved document versions.
- [ ] Continue improving professional document preview and formatting.

### Existing screens

- [ ] Continue improving People with access.
- [ ] Improve dense permission-management screens.
- [ ] Apply organized sections to long forms.
- [ ] Preserve accurate historical meeting information.
- [ ] Continue reviewing all remaining screens in the screen inventory.

## 5. Compatibility and responsive design

The application must adapt to different devices and users.

Test representative workflows on:

- A small Android phone.
- A standard Android phone.
- A large Android phone.
- A tablet.
- An older supported Android version.
- A current supported Android version.
- Normal and maximum font settings.
- Light and dark themes.
- English and Dhivehi.

Check navigation, dialogs, scrolling, keyboard interaction and screen rotation.

Do not assume that a screenshot generated by the development environment proves that the same screen works correctly on a real device.

The screen must also remain stable when Android recreates it following configuration changes.

## 6. Stability and performance acceptance

Before publication, verify:

- [ ] No crashes during principal workflows.
- [ ] No application freezes.
- [ ] No unnecessary waiting during navigation.
- [ ] No repeated loading of unchanged information without justification.
- [ ] No excessive network requests.
- [ ] No unnecessary background processing.
- [ ] No loss of saved information when the application closes.
- [ ] No duplicate records after repeated tapping.
- [ ] Safe handling of slow connections.
- [ ] Safe handling of interrupted uploads.
- [ ] Reliable behavior when a server is temporarily unavailable.
- [ ] Correct recovery after reconnecting.
- [ ] Clear distinction between locally pending and successfully synchronized changes.
- [ ] Reasonable memory, battery and storage consumption.

Test with realistic amounts of data, not only organisations containing a few demonstration records.

Include organisations with many members, committees, classes, transactions, messages and historical documents.

Record actual performance measurements rather than simply reporting that the application is fast.

## 7. Security and data protection

No visual improvement or new functionality may weaken the protections established in our previous security reviews.

Verify:

- [ ] Authentication.
- [ ] Cross-organisation isolation.
- [ ] Role-based authorization.
- [ ] Server-side validation.
- [ ] Protection of sensitive personal information.
- [ ] Protection of approved financial records.
- [ ] Approval integrity.
- [ ] Audit-history requirements.
- [ ] Protection against unauthorized modifications.
- [ ] Safe handling of concurrent updates.
- [ ] Secure secret storage.
- [ ] Release-signing verification.
- [ ] Secure notifications.
- [ ] Appropriate abuse prevention.
- [ ] Backup and restoration.
- [ ] Compatibility between deployed rules and supported app versions.

New features such as inventory, quizzes and messaging require their own security review.

A feature must not be considered secure merely because its normal interface hides unauthorized actions.

## 8. Role-based experience

Test the application from the perspective of:

- Organisation owner.
- Organisation administrator.
- Finance officer.
- Committee chairperson.
- Minute taker.
- Ordinary committee member.
- Ordinary organisation member.
- Class manager.
- Teacher only.
- Student only.
- Person holding multiple roles.
- Inventory officer.
- Quiz administrator.
- Quiz participant.
- Platform administrator.
- Person with restricted or recently revoked access.

Each person should see a useful, professionally organized interface containing the appropriate capabilities.

Users must not be overwhelmed with irrelevant administrative information.

Multiple roles must work together intelligently without duplicating controls or granting unauthorized access.

## 9. Complete screen-inventory acceptance

Maintain the complete screen inventory as a living document.

Include every screen, dialog, important state, role-dependent variation and exported document type.

For each item, record:

- Screen name.
- Area or feature.
- Implementation status.
- Visual review status.
- English and Dhivehi verification.
- Light and dark verification.
- Large-font verification.
- Screen-reader verification.
- Functional testing.
- Relevant security testing.
- Last verified build.
- Remaining issues.

Use the following statuses:

1. Not yet reviewed.
2. Improvement required.
3. Improved, awaiting verification.
4. Verified and accepted.
5. Regression identified.

A screen must not be marked verified merely because it compiles or its automated tests pass.

## 10. Prevent repeating previous mistakes

The developer must learn from every review.

Previously discovered issues must become permanent regression checks where practical.

These include:

- Overlapping headers.
- Search controls covered by scrolling content.
- Crowded layouts when the keyboard opens.
- Invisible dark-theme icons.
- Clipped dialog titles.
- Incorrect right-to-left alignment.
- Untranslated dynamic strings.
- Duplicate announcements.
- Excessive long forms.
- Misleading status wording.
- Inconsistent button hierarchy.
- Unnecessary repeated information.
- Inaccessible interaction alternatives.
- Unsafe concurrent changes.

When correcting a shared component, inspect every important screen that uses it.

Do not wait for the reviewer to discover the same issue repeatedly.

## 11. Permanent rating system

For every significant release, provide evidence for independent assessment in the following categories:

1. Visual attractiveness.
2. Design consistency.
3. Navigation.
4. Workflow intelligence.
5. Screen-reader accessibility.
6. Large-font accessibility.
7. Localization.
8. Performance.
9. Functional reliability.
10. Security.
11. Document quality.
12. Overall user experience.

Rating interpretation:

- 1–3: Unacceptable.
- 4–5: Basic implementation requiring substantial improvement.
- 6–7: Functional but insufficiently polished.
- 8: Professional and approaching premium quality.
- 9: Premium, polished and thoroughly verified.
- 9.5: Exceptional quality.
- 10: Outstanding performance against the defined criteria, supported by comprehensive evidence.

Do not award scores based solely on development effort, number of features or number of automated tests.

Unverified categories must be marked unverified rather than receiving an assumed passing score.

## 12. January 1 launch priorities

We have a very short time before the owner's intended initial launch on 1 January 2027.

I recommend classifying the remaining work as follows.

### Priority 0 — Release blockers

These must be resolved before public publication:

- Security vulnerabilities.
- Data loss or corruption.
- Broken permissions.
- Incompatible database rules.
- Incorrect financial or approval calculations.
- Broken sign-in or account switching.
- Inaccessible essential workflows.
- Crashes and serious freezes.
- Unreliable updating or signing.
- Incorrect exposure of sensitive information.
- Unreliable backup and recovery arrangements.

### Priority 1 — Initial premium experience

Complete these wherever possible before launch:

- Excellent Home and navigation.
- Polished sign-in.
- Consistent settings.
- Professional primary dashboards.
- Clear and attractive forms.
- Reliable finance, membership and committee workflows.
- Improved inventory, quizzes and messaging.
- Consistent large-font layouts.
- Complete English and Dhivehi.
- Consistent light and dark themes.

### Priority 2 — Future enhancements

These can be scheduled after the initial launch, provided their absence does not compromise existing functionality:

- Additional advanced communication features.
- Expanded reports and analytics.
- Further workflow automation.
- Additional customization.
- Improvements to less frequently used screens.
- Optional integrations.

Do not rush incomplete advanced features into the initial public release merely to increase the feature count.

If a new tool is not sufficiently ready, consider keeping it disabled for general users until its acceptance criteria are satisfied.

## 13. Final release evidence

Before requesting approval to publish, provide:

- [ ] Exact build number.
- [ ] Signed test APK.
- [ ] Confirmation of signing identity.
- [ ] Full automated test results.
- [ ] Database rules test results.
- [ ] Server test results, where applicable.
- [ ] Real built screenshots.
- [ ] Updated screen inventory.
- [ ] Known remaining issues.
- [ ] Compatibility results.
- [ ] Backup and recovery procedure.
- [ ] Deployment and rollback or forward-recovery plan.
- [ ] Clear release notes.
- [ ] Short real-device recording guide for the owner.

Separate verified results from assumptions.

Do not describe the application as completely tested if some screen types, roles or devices remain unverified.

## 14. Launch-day readiness

The initial public release should also include:

- A professional application name, icon and presentation.
- Clear onboarding or introductory guidance.
- Easily accessible download and update instructions.
- An accessible way to contact support.
- Appropriate privacy information.
- Clear explanations of organisation management and invitation requirements.
- A reliable mechanism for reporting bugs.
- Monitoring of important service failures after launch.

Prepare the release candidate sufficiently early to allow testing and correction before publication.

Do not deploy incompatible database or server changes without confirming the release sequence.

## 15. Permanent development discipline

Please preserve this checklist in the repository as a permanent quality standard, for example:

docs/PRODUCT_QUALITY_STANDARD.md

Update the screen inventory and regression tests alongside every significant change.

For subsequent development, follow this sequence:

1. Understand the user's actual requirements.
2. Design the appropriate workflow.
3. Apply the established visual and accessibility standards.
4. Implement securely.
5. Run targeted and full regression tests.
6. Inspect actual built screens.
7. Correct discovered issues.
8. Provide evidence.
9. Obtain review where required.
10. Publish only when the relevant acceptance conditions are satisfied.

Please work efficiently and deliver improvements in substantial, well-tested batches.

Our purpose is not to create an application specifically for blind users while neglecting sighted users, or to create a beautiful application that excludes people with disabilities.

We are creating one exceptionally professional application for everyone.

A sighted user should admire its visual design. A low-vision user should find it comfortable. A blind user should be able to operate it independently. Every organisation should be able to trust its stability, privacy and reliability.

That is the quality standard I expect NGO Manager to achieve and maintain.

---

## Regression checks kept in this repository (developer)

Problems found in earlier reviews, each now checked automatically where a test can see it:

| Earlier problem | Kept from coming back by |
|---|---|
| Overlapping headers, search hidden by scrolling | `ClassicPage` keeps the heading and search above the list; `LargeTextTest` and the 200 % screenshots |
| Clipped dialog titles at large text | Screenshot "23 A confirmation dialog, text at 200 percent" |
| Invisible dark-theme icons | Dark screenshots of every new screen (`ScreenshotsTest`, `shots/ScreenshotsTest`) |
| Figures breaking words in narrow cards | `figuresPerLine`, tested in `DocxTest.figureCardsWrapEvenlyInsteadOfBreakingWords` |
| Untranslated texts | `TranslationsTest` (every text in both languages), `DhivehiRuntimeTextsTest` (every plural and filled text in Thaana) |
| Wrong right-to-left in documents | `DocxTest` (direction per paragraph; Thaana in Faruma) |
| Empty field labels not read | `TextInput` reads the label before a filled field; checked in the sign-in and form tests |
| Duplicate announcements | `ReadingOrderTest` (one stop per item, in order) |
| Misleading status wording (draft called official, "nothing" when records wait) | `LiveReportWritingTest`, `AnnualReportTest` |
| Long forms | Forms in parts (meetings, quizzes, tasks): `MeetingPartsTest`, `QuizzesTest`, `TasksTest` |
| Unsafe concurrent changes, unauthorised writes | Database rules tests (`firebase/tests`, 286 at the time of writing) |

When a shared component changes (`ClassicList`, `TextInput`, `Page`, figures, headings), every screen using it is
covered by the tests above and the screenshots are made again and looked at before the build.

## Status words used in docs/SCREENS.md
1. Not yet reviewed. 2. Improvement required. 3. Improved, awaiting verification. 4. Verified and accepted (only after the
owner's real-device check). 5. Regression identified. A screen is never marked verified because it compiles or its tests
pass.
