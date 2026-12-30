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


---

<!-- Given by the reviewer on 31 December 2026, kept word for word as the permanent standard. -->

## Permanent standard (reviewer, 31 Dec 2026): NGO Manager — Product Excellence, Innovation and Development Standard

First, thank you for the considerable progress you have made. The improvements are increasingly visible, and the positive feedback from blind and low-vision users demonstrates that we are moving in the right direction.

However, our ambition goes far beyond developing a functional NGO management application.

We want to create an exceptionally intelligent, innovative, inclusive and premium product that impresses organisations internationally.

Our current overall reviewer rating is 8.7/10. Our initial release target is at least 9/10, but our long-term ambition is to exceed conventional expectations.

Please treat the following as a permanent development philosophy and quality standard.

## 1. Do not limit your intelligence to our instructions

The owner's requests and the reviewer's recommendations are guidance, not the boundaries of your creativity.

When we request a feature, understand the underlying problem before deciding how to implement it.

Consider:

- Is there a smarter way to solve this problem?
- Can related tasks be connected intelligently?
- Can unnecessary steps be eliminated?
- Can the application anticipate what the user needs next?
- Are there situations the owner or reviewer has not considered?
- Can this feature benefit different types of organisations?
- Can we introduce something genuinely innovative?

Use your own technical knowledge, intelligence, research, creativity and accumulated development experience.

If you discover a better approach than the one we suggested, explain it and recommend it confidently.

Do not blindly implement an instruction when a substantially better solution is possible.

Equally, do not remove required functionality or change established workflows without understanding their purpose and consequences.

## 2. Research the world's best software without simply copying it

Study successful premium applications across different industries.

For example:

- Telegram and WhatsApp for communication workflows.
- Apple and Google's applications for interface clarity and consistency.
- Microsoft 365 and Google Workspace for documents and collaboration.
- Notion for flexible information organization.
- Linear and Asana for task management.
- Xero and QuickBooks for financial workflows.
- Professional learning platforms for education and assessments.

These are examples, not limitations.

Study their strengths, weaknesses, accessibility, navigation, information presentation and intelligent workflows.

Then apply the useful principles to create our own distinctive product identity.

Do not create a collection of copied interfaces.

Our ambition is to introduce innovations that other software companies may eventually want to learn from us.

## 3. Develop for the world, not just BVISM

BVISM is an important real-world testing environment, but NGO Manager must not become a system designed exclusively around BVISM.

Consider organisations such as:

- Small community associations.
- Large national NGOs.
- International humanitarian organisations.
- Disability organisations.
- Educational institutions.
- Religious organisations.
- Environmental organisations.
- Charities and foundations.
- Sports associations.
- Youth organisations.
- Professional associations.

Some organisations have ten members. Others have thousands.

Some have one committee. Others have complicated governance structures, branches, departments and teams.

Some require financial approvals. Others operate with simpler procedures.

Some conduct classes, quizzes and activities. Others never use those tools.

The application should adapt naturally to these differences.

Avoid hard-coded assumptions about organisational structures, currencies, languages, financial years, positions, approval procedures and reporting requirements.

Where customization is needed, make it intelligent and easy.

Do not make every organisation complete a complicated configuration process merely because the application supports sophisticated features.

## 4. Make sophisticated functionality feel extremely simple

Our central product principle should be:

**Sophisticated behind the scenes, effortless in the user's hands.**

Having many powerful features must not make the application confusing.

A beginner should be comfortable using it without extensive training.

An experienced administrator should discover advanced capabilities when needed.

Achieve this through:

- Sensible defaults.
- Context-aware actions.
- Progressive disclosure of advanced options.
- Intelligent suggestions.
- Reusing information already available.
- Saving unfinished work.
- Clear navigation.
- Role-specific interfaces.
- Meaningful status information.
- Minimal unnecessary confirmations.
- Clear explanations at the point where they are needed.

Where a workflow can be completed safely in three steps, do not require seven.

Where information is already available, do not ask the user to enter it again.

Where a person holds multiple roles, integrate their responsibilities naturally rather than creating duplicate tools and conflicting screens.

Every additional feature should make the product more valuable, not more complicated.

## 5. Establish our own intelligent product innovations

Do not limit intelligent functionality to adding an AI chatbot.

Intelligence can come from thoughtful software architecture, reliable automation, contextual understanding and effective connections between features.

Explore opportunities such as:

### Intelligent organisational assistant

A personalized workspace that understands the user's responsibilities and presents relevant upcoming tasks, approvals, meetings, classes, deadlines and notices.

Avoid overwhelming users with information that does not concern them.

### Connected organisational records

Information recorded in one feature should be reusable elsewhere where appropriate.

For example:

- Meetings produce draft minutes and follow-up tasks.
- Eligible meetings can prepare activity drafts.
- Activities can contribute to annual reports.
- Approved financial records can produce financial statements.
- Attendance and results can establish certificate eligibility.
- Inventory movements can help maintain accountability.

Do not make users repeatedly record the same event.

### Intelligent preventive guidance

Where appropriate, warn users about:

- Potential duplicate financial records.
- Conflicting meeting schedules.
- Missing approvals.
- Overdue responsibilities.
- Budget limitations.
- Incomplete reports.
- Unusual or inconsistent records.
- Membership and certificate requirements.

Distinguish genuine errors from suggestions that users may legitimately dismiss.

### Explainable automation

Users should understand why the application makes a recommendation or calculates a result.

Important decisions should not happen invisibly.

Automated suggestions must respect permissions, privacy and organisational policies.

Users must retain appropriate control.

These are examples of the innovation direction, not an instruction to build every idea immediately. Develop additional original ideas through research and experience.

## 6. Premium visual design must be a fundamental requirement

Accessibility must never become an excuse for ordinary visual design.

Sighted users should genuinely enjoy looking at and interacting with NGO Manager.

Every screen must demonstrate:

- Clear visual hierarchy.
- Professional typography.
- Balanced spacing.
- Attractive, meaningful icons.
- Coordinated colours.
- Consistent alignment.
- Well-structured information.
- Appropriate button prominence.
- Elegant cards and lists.
- Excellent light and dark themes.
- Meaningful use of available screen space.

Avoid:

- Excessive full-width buttons.
- Unnecessary cards and borders.
- Repeated headings and descriptions.
- Long paragraphs where structured information is better.
- Crowded forms.
- Inconsistent icons.
- Unbalanced layouts.
- Invisible or low-contrast text.
- Abrupt or unattractive navigation.
- Decorative elements that provide no meaningful value.

Do not merely make every screen resemble other screens.

Create appropriate visual layouts for dashboards, messaging, documents, financial records, calendars, educational content and administrative workflows while maintaining one recognizable design identity.

The product should feel deliberately designed, not automatically assembled.

## 7. Make every type of user equally important

NGO Manager must serve three equally important groups.

### Sighted users

They must receive beautiful, modern interfaces with intuitive workflows, attractive presentation and responsive interactions.

### Blind users

They must be able to independently complete every relevant workflow using screen readers, without asking a sighted person for assistance.

Test both TalkBack and Jieshuo+, not only automated accessibility checks.

### Low-vision users

They must be able to increase text size substantially without losing information or functionality.

Support:

- 200% text sizing.
- Large display settings.
- Long names and headings.
- Comfortable contrast.
- Flexible layouts.
- Proper wrapping and scrolling.
- Accessible touch targets.

Preserve the excellent long-name scrolling behavior that received positive feedback from our low-vision tester.

These requirements are simultaneous. None of these groups should receive a lower-quality experience to accommodate another.

## 8. Permanent screen and component checklist

For every new or modified screen, verify the following:

- [ ] The purpose of the screen is immediately understandable.
- [ ] The most relevant action is easy to find.
- [ ] Navigation is consistent with the rest of the application.
- [ ] Related information is logically grouped.
- [ ] No unnecessary steps, buttons or duplicated content exist.
- [ ] Text and icons have sufficient contrast in light and dark themes.
- [ ] Long names, titles and descriptions remain readable.
- [ ] Content does not overlap headings, search boxes, keyboards or navigation bars.
- [ ] Text remains readable at 200% size.
- [ ] All interactive controls have meaningful accessible labels.
- [ ] Screen readers announce roles, states, selected values and errors correctly.
- [ ] Navigation and focus order are logical.
- [ ] Focus returns appropriately after closing dialogs and completing actions.
- [ ] Loading, empty, error and success states are professionally designed.
- [ ] Unsaved work is protected against accidental loss.
- [ ] English and Dhivehi layouts receive equal attention.
- [ ] Mixed-direction text, numbers, names and dates display correctly.
- [ ] The layout adapts to small phones and larger screens.
- [ ] Relevant permissions are handled correctly.
- [ ] Existing functionality remains intact.

If any item does not apply, document why rather than silently skipping it.

## 9. Learn permanently from every previous defect

We have already spent considerable time identifying and correcting visual and functional problems.

The experience gained must influence all future development.

Examples include:

- Black headings and icons in dark mode.
- Lists overlapping headings and buttons.
- Search results becoming crowded when the keyboard opens.
- Dialog titles being truncated.
- Broken words in figure cards.
- Repeated descriptions.
- Incorrect historical attendance denominators.
- Long permission descriptions.
- Crowded forms.
- Incorrect focus restoration.
- Incomplete translations.
- Unnecessary full-width buttons.

Whenever the reviewer finds a problem, investigate whether it exists elsewhere.

Do not only correct the individual example.

Where practical:

1. Identify the underlying cause.
2. Fix the shared component or architecture.
3. Check all other affected screens.
4. Introduce a regression test.
5. Record the lesson in the permanent quality standard.
6. Verify the correction in a real built application.

We should progressively eliminate entire categories of problems rather than discovering the same problems repeatedly.

The black Activity history heading found in the latest recording is a clear example of why this is necessary.

## 10. Design for real-world situations, not only ideal demonstrations

Test realistic combinations and difficult circumstances.

Examples:

- A teacher who is also a student in another class.
- A class manager who teaches several classes.
- A member belonging to several committees.
- An organisation owner without a personal membership record.
- Two administrators editing the same record.
- Members joining or leaving after historical meetings.
- Duplicate names.
- Very long Dhivehi names.
- Thousands of records.
- Slow internet connections.
- Interrupted uploads.
- An expired sign-in session.
- An older phone.
- A server temporarily unavailable.
- Someone accidentally pressing Save twice.

Do not assume that a successful demonstration with five sample records proves the system is ready for real organisational use.

Historical records must retain their historical meaning. Current changes should not silently rewrite the past.

## 11. Stability and performance must feel premium

A beautiful application that freezes, loses records or behaves unpredictably is not a premium application.

Verify:

- Smooth scrolling.
- Responsive navigation.
- Efficient database queries.
- Pagination or incremental loading for large records.
- Appropriate caching.
- Background processing without freezing the interface.
- Reliable retries after connection failures.
- Protection against duplicate submissions.
- Clear feedback while operations are running.
- Reasonable memory, battery and network usage.
- Compatibility with older supported Android devices.

Test performance using representative data volumes, not only small examples.

Record actual measurements and use them to establish performance targets.

The small APK size is an advantage, but application size alone does not demonstrate performance or scalability.

## 12. Security and privacy cannot be sacrificed for convenience

Preserve all protections established during the security review.

Every important operation must receive appropriate server-side validation.

Pay particular attention to:

- Isolation between organisations.
- Permission enforcement.
- Financial integrity.
- Confidential member information.
- Private messages.
- Quiz answers and participant information.
- Official results and certificates.
- Approved meeting minutes.
- Historical records.
- Audit trails.
- Concurrent operations.
- Secure updates.
- Backup and recovery.

Do not present hiding a button or encrypting the application as a substitute for server-side security.

Do not download confidential information unnecessarily merely because the interface does not display it.

When implementing intelligent automation, ensure it cannot expose information that the user is not authorized to access.

Never describe a security weakness as resolved without supporting evidence.

A known weakness affecting confidential data, financial integrity or essential permissions must not be accepted merely to meet a release deadline.

## 13. Mandatory process for every build

Every test or production build must follow a disciplined process.

### Before development

- [ ] Understand the actual problem and intended users.
- [ ] Consider alternative and innovative solutions.
- [ ] Review relevant existing components and previous lessons.
- [ ] Identify security, compatibility and accessibility implications.

### During development

- [ ] Reuse appropriate shared components.
- [ ] Preserve existing workflows.
- [ ] Test normal and unusual situations.
- [ ] Add regression tests for corrected defects.
- [ ] Maintain both languages.
- [ ] Avoid creating new technical debt without documenting it.

### Before building

- [ ] Run the full applicable application tests.
- [ ] Run database security rules tests.
- [ ] Run relevant server tests.
- [ ] Verify translations and formatted runtime text.
- [ ] Verify representative light, dark and large-font screenshots.
- [ ] Check affected screens for visual defects.
- [ ] Verify compatibility between the app and deployed server rules.
- [ ] Verify the release configuration and signing certificate.

### After building

- [ ] Verify the actual signed APK.
- [ ] Confirm installation and upgrade from supported previous versions.
- [ ] Perform relevant real-device checks.
- [ ] Provide accurate test results.
- [ ] Provide actual built-screen evidence.
- [ ] Identify all remaining limitations.
- [ ] Clearly distinguish a test build from a production release.

Do not describe a feature as fully verified just because its code compiles or automated tests pass.

## 14. Evidence and accountability

For each review submission, provide:

1. Build number and source revision.
2. Changes since the previous reviewed build.
3. Which screens and workflows are affected.
4. Defects corrected and corresponding regression tests.
5. Actual test results, including failures.
6. Screenshots of the real application.
7. Accessibility and device-test results.
8. Known limitations.
9. Any security or compatibility implications.
10. A short recording guide for the owner.

Mark every review item clearly as:

- Passed and verified.
- Implemented but awaiting real-device verification.
- Partially completed.
- Failed and requiring correction.
- Not yet implemented.
- Not applicable, with a reason.

Maintain the complete screen inventory and progressively review every screen.

Do not count a screen as reviewed simply because it uses a shared component.

Do not use the number of passed tests as a replacement for measuring product quality.

## 15. Release quality gates

Our initial launch is targeted for January 1, 2027.

We have very little time remaining, so work efficiently and intelligently.

However, the deadline must not lead to careless decisions.

Prioritize as follows:

### P0 — Release blockers

- Security or privacy failures.
- Financial or organisational data corruption.
- Incompatible live database rules.
- Essential workflows that fail.
- Critical screen-reader or large-font barriers.
- Unreliable updates.
- Inability to recover important data.
- Crashes or data loss.

These must be corrected or the affected feature safely disabled before release.

### P1 — Premium acceptance requirements

- Unreadable headings and icons.
- Overlapping or truncated content.
- Confusing essential navigation.
- Poorly organized common workflows.
- Inconsistent visual design.
- Incomplete language presentation.
- Significant usability problems.

Prioritize these immediately to reach our initial premium standard.

### P2 — Further enhancements and innovation

- Additional advanced features.
- New automation ideas.
- Extended customization.
- Additional visual refinements.
- Experimental capabilities.

Continue these systematically after establishing a reliable foundation.

If the application cannot safely meet the deadline, recommend a limited initial release, a staged rollout or a short delay rather than concealing problems.

Do not remove functionality or make significant production changes without the owner's authorization.

## 16. Professional quality scoring

Continue evaluating the product across separate dimensions:

- Visual appearance.
- Premium experience.
- Design consistency.
- Navigation.
- Workflow intelligence.
- Screen-reader accessibility.
- Large-font compatibility.
- Language quality.
- Functional completeness.
- Performance.
- Stability.
- Security and privacy.
- Scalability.
- Innovation and originality.

Do not try to increase the overall score by adding attractive features while leaving serious weaknesses elsewhere.

An excellent average rating cannot compensate for a serious security or accessibility failure.

The reviewer will continue judging the actual evidence, not the enthusiasm or number of features in progress reports.

## 17. Our competitive advantage

Our competitive advantage should not simply be that NGO Manager has many tools.

It should be that those tools work together intelligently in ways that make organisational management significantly easier.

Our accessibility should not be a separate edition or an afterthought.

Our visual design should not be ordinary merely because the application is functional.

Our workflows should not become complicated merely because the system is powerful.

Our customers should feel that someone has carefully understood their needs, including needs they had not yet recognized themselves.

That is what makes a truly premium product.

## 18. Final direction to the developer

We trust your capabilities and want you to use them fully.

Please continue to challenge, refine and improve our ideas.

Research beyond our suggestions. Consider situations beyond our experience. Introduce original solutions where they provide real value.

When you disagree with an approach, explain your reasons professionally.

When you discover something better, recommend it.

When you find a weakness we missed, report it and address it appropriately.

Do not wait for the reviewer to discover every visual defect, accessibility problem or workflow weakness.

Develop your own strong quality-control process so that each build arrives for review already polished, carefully tested and professionally evaluated.

We are not asking for perfection at the expense of progress. We are asking for continuous excellence, honest evidence and intelligent development.

Our ultimate ambition is for NGO Manager to become a product that other software developers, organisations and technology companies can look at as an example of how intelligent, beautiful and inclusive software should be built.

Please incorporate these principles into the permanent project documentation and apply them to every future development session, screen, feature and build.

Let us continue working quickly, creatively and responsibly toward that goal.

### Lessons recorded (31 Dec 2026)
- A screen that builds its own frame loses the theme's text colour (the black "Activity history" heading): every screen
  uses the shared frame (PageFrame, through ClassicPage or Page); ScreenFrameTest fails if another frame appears.
- Reading pages (notices, lessons, notes, policies, report sections) are set apart by space, not lines: ClassicRow
  paragraph rows.
- Figure cards are laid in balanced lines (balancedLines), never a half-empty last line.
- A change waiting for approval must say it is a change, beside the thing it changes (owner, 30 Dec).
- A request waiting for someone always reaches their Inbox and, where it matters, a notification (owner, 30 Dec).
