# NGO Manager - every screen

A living list (docs/DESIGN_SYSTEM.md, section 12): every function in the app that draws a page, by area, made from the
code by a script (tools/screens.py in the workspace) so none is missed; dialogs and states belong to their page.
Columns: Redesigned = approved in the design rounds; Changed = worked on since the review began (21 Dec); Tested = a test
opens it; Large text = a test opens it at 200% text on a small phone; Pictures = in the reviewer's pictures; Reviewer =
approved for testing; Open = known points still to do. Both languages: every text of every screen is in English and
Dhivehi (a test refuses a build otherwise), so it is not a column. Real screen readers: the owner checks with TalkBack and
Jieshuo+ on his phone and in his recordings, area by area (below); not yet tracked screen by screen.

Total: 288 screens in 20 areas; 20 approved in the design rounds, 174 changed since 21 Dec, 105 tested, 6 tested at large text, 10 approved for testing by the reviewer.

Owner's recordings so far (real phone, screen reader and large text by a colleague): Home, the tools, Classes (as manager
and as teacher), Meetings and committees, the annual report, notices, finance. Still to record: a student-only account.

## finance (52)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| BankHolderPage | BankRoles.kt | Someone in a bank role: |  |  |  |  |  |  |  |
| BankRolesPage | BankRoles.kt | The people in each bank role, each opening to change; |  |  | yes |  |  |  |  |
| BankRulePage | BankRoles.kt | The decision's rule, said as a reminder on payments ("At least 2 approvers besides the one who makes it"). |  |  |  |  |  |  |  |
| BudgetEditPage | BudgetScreens.kt | Adding or changing a budget, in parts like Set up a group (owner, 2026-11-08): |  |  | yes |  |  |  |  |
| BudgetPage | BudgetScreens.kt | One budget: |  |  | yes |  |  |  |  |
| BudgetYearPage | BudgetScreens.kt | Every budget of a year, with what was planned, spent and left and the money raised for it, and the totals (owner, 2026-11-01): |  |  |  |  |  |  |  |
| BudgetsPage | BudgetScreens.kt | The budgets, open ones first, each with what is planned, spent and left; |  |  |  |  |  |  |  |
| DecisionPickPage | BudgetScreens.kt | Choosing the meeting decision that approved a budget: |  |  |  |  |  |  |  |
| EventNamePickPage | BudgetScreens.kt | Choosing an event name already in the books to make a budget of (owner, 2026-11-08): |  |  |  |  |  |  |  |
| LinkEntriesPage | BudgetScreens.kt | Linking the payments a filter shows to a budget at once (owner, 2026-11-01: |  |  | yes |  |  |  |  |
| MovePage | BudgetScreens.kt | Moving money from one line of a budget to another, with why (kept with the budget and in the history). |  |  |  |  |  |  |  |
| PlacePaymentsPage | BudgetScreens.kt | Putting a budget's payments that are on no line on their lines in one step (owner, 2026-11-03: |  |  | yes |  |  |  |  |
| PlanSuggestionsPage | BudgetScreens.kt | Finance, Budgets, "Plan 2027": |  |  | yes |  |  |  |  |
| BudgetsImportPage | BudgetsImportScreen.kt | Importing budgets (owner, 2026-11-10), chosen on the import page, with the same steps as the other imports: |  | yes | yes |  |  |  |  |
| ContactEditPage | ContactScreens.kt | Correcting one contact: |  | yes | yes |  |  |  |  |
| ContactPage | ContactScreens.kt | Choosing who was paid (or who paid): |  | yes | yes |  |  |  |  |
| ContactsPage | ContactScreens.kt | Finance -> Contacts: |  | yes |  |  |  |  |  |
| MemberChoicePage | ContactScreens.kt | "This is a member": |  | yes |  |  |  |  |  |
| NewContactPage | ContactScreens.kt | Adding someone new: |  | yes |  |  |  |  |  |
| SortContactsPage | ContactScreens.kt | "Which of your contacts are people?" (owner, 2026-12-01): |  | yes | yes |  |  |  |  |
| CoverPage | EntryForm.kt | Covering a part bigger than its line has left from the budget's other lines, as professional budgets do (a virement): |  |  |  |  |  |  |  |
| EntryForm | EntryForm.kt | Recording money in, money out, a transfer or a refund (or changing one). |  |  |  |  |  |  |  |
| PurposePage | EntryForm.kt | Choosing the event or project a line was for (a budget, one named before, a new one typed, or none), or its label. |  |  |  |  |  |  |  |
| EntriesPage | EntryScreens.kt | Every entry the filter lets through, each said as one sentence. |  | yes |  |  |  |  |  |
| EntryFilterPage | EntryScreens.kt | The filter's own page: |  | yes |  |  |  |  |  |
| EntryPage | EntryScreens.kt | One entry: | yes | yes | yes |  | yes |  |  |
| NotApprovePage | EntryScreens.kt | Not approving an entry, with a short reason for the one who recorded it. |  | yes | yes |  |  |  |  |
| AccountPage | FinanceArea.kt | One account: |  |  |  |  |  |  |  |
| AttachReceiptPage | FinanceArea.kt | Entries without a receipt, newest first, to attach the shared one to. |  |  |  |  |  |  |  |
| FinanceArea | FinanceArea.kt | Finance: |  |  |  |  |  |  |  |
| FinanceHome | FinanceArea.kt | The balances and totals at the top of Finance. | yes |  | yes |  | yes | approved for testing |  |
| MyMoneyPage | FinanceArea.kt | "Your money entries" (from Home), live: |  |  | yes |  |  |  |  |
| SharedReceiptPage | FinanceArea.kt | A receipt was shared into the app: |  |  |  |  |  |  |  |
| FinanceExportPage | FinanceExportPage.kt | Exporting the entries the list shows, as members and activities are exported (owner, 2026-11-16: |  |  |  |  |  |  |  |
| AccountEditPage | FinanceSetup.kt | Adding or changing an account: |  | yes |  |  |  |  |  |
| ApprovalPage | FinanceSetup.kt | When money out, money in or transfers need approval: |  | yes |  |  |  |  |  |
| BillRulePage | FinanceSetup.kt | The bill rule (owner, 2026-11-14): |  | yes |  |  |  |  |  |
| FinanceImportPage | FinanceSetup.kt | Importing entries kept before the app (an old cash book) from an Excel or CSV file or pasted rows, step by step like the members import: |  | yes |  |  |  |  |  |
| FinanceQuestionsPage | FinanceSetup.kt | The organisation's own questions on money in and money out (a project code, a receipt number from the shop, "paid by cheque?"...): |  | yes |  |  |  |  |  |
| FinanceSetupArea | FinanceSetup.kt | Set up finance (finance.setup): |  | yes |  |  |  |  |  |
| KindsPage | FinanceSetup.kt | The kinds of income or spending: |  | yes |  |  |  |  |  |
| NewPeoplePage | FinanceSetup.kt | "Which new contacts are people?" on importing money: |  | yes | yes |  |  |  |  |
| ImportsPage | ImportScreens.kt |  |  |  |  |  |  |  |  |
| UndoImportPage | ImportScreens.kt |  |  |  |  |  |  |  |  |
| AddPaperPage | Papers.kt | Adding a paper: |  |  |  |  |  |  |  |
| PaperPage | Papers.kt | One paper: |  |  |  |  |  |  |  |
| ReceiptFillPage | ReceiptFill.kt | What the receipt says, before anything goes into the form (owner, 2026-11-10: |  |  |  |  |  |  |  |
| ReceiptPage | Receipts.kt | An entry's receipt: |  |  |  |  |  |  |  |
| RequestForm | RequestScreens.kt | Asking for money: |  |  |  |  |  |  |  |
| RequestPage | RequestScreens.kt | One request: |  |  | yes |  |  |  |  |
| RequestsPage | RequestScreens.kt | Requests, chosen by their state: |  |  |  |  |  |  |  |
| SummariesPage | Summaries.kt | The published summaries: |  |  | yes |  |  |  |  |

## classes (49)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| CardDesignPage | CardDesign.kt | A class's report card design, from its settings (owner, 2026-12-18): |  | yes | yes |  |  |  | zoom on the page picture |
| CalendarArea | ClassCalendarScreens.kt | The timetable and calendar of one's classes (owner, 2026-12-03: |  | yes |  |  |  |  |  |
| DayPage | ClassCalendarScreens.kt | One day: |  | yes |  |  |  |  |  |
| EntryPage | ClassCalendarScreens.kt | One entry of the academic calendar: | yes | yes | yes |  | yes |  |  |
| MonthPage | ClassCalendarScreens.kt | A month, day by day (owner, 2026-12-06: |  | yes |  |  |  |  |  |
| ChangePage | ClassChanges.kt | One day changed: |  | yes |  |  |  |  |  |
| ChangesArea | ClassChanges.kt | A class's days changed (owner, 2026-12-03: |  | yes |  |  |  |  |  |
| AskExcusePage | ClassExcuses.kt | A student asks to be excused from a coming class (owner, 2026-12-03): |  |  |  |  |  |  |  |
| ExcusesArea | ClassExcuses.kt | Requests to be excused, for the class's teachers and those who look after it: |  |  |  |  |  |  |  |
| JoinPage | ClassJoinScreens.kt | Joining this class into another from a day (owner, 2026-12-03: |  |  |  |  |  |  |  |
| LessonFormPage | ClassLessons.kt | Writing or changing a lesson: |  |  |  |  |  |  |  |
| LessonPage | ClassLessons.kt | One lesson: |  |  |  |  |  |  |  |
| LessonsArea | ClassLessons.kt | A class's lesson notes (owner, 2026-12-06): |  |  |  |  |  |  |  |
| GradesPage | ClassPlan.kt | The grades, highest first: |  | yes |  |  |  |  |  |
| PartPage | ClassPlan.kt | One part of the result: |  | yes |  |  |  |  |  |
| PlacesPage | ClassPlan.kt | Places (owner, 2026-12-03 and 12-16): |  | yes |  |  |  |  |  |
| PlanPage | ClassPlan.kt | A class's assessment plan (owner, 2026-11-17: |  | yes | yes |  |  |  |  |
| AnswerWorkPage | ClassQuestions.kt | A student answers work in the app (owner, 2026-12-02): |  | yes |  |  |  |  |  |
| QuestionPage | ClassQuestions.kt | One question: |  | yes |  |  |  |  |  |
| QuestionsListPage | ClassQuestions.kt | The questions of work answered in the app, as a list (the owner's rule: |  | yes |  |  |  |  |  |
| MemorisedImportPage | ClassRecitation.kt | Bringing in what each student memorised: |  | yes |  |  |  |  |  |
| MemorisedPage | ClassRecitation.kt | How much each student has memorised (owner, 2026-12-03: |  | yes |  |  |  |  |  |
| RecitationStudentPage | ClassRecitation.kt | Examining one student (owner, 2026-12-03): |  | yes |  |  |  |  |  |
| RecitationTestPage | ClassRecitation.kt | A recitation test's students: |  | yes |  |  |  |  |  |
| verseError | ClassRecitation.kt |  |  | yes |  |  |  |  |  |
| MyClassPage | ClassResultsScreens.kt | A student's own page (owner, 2026-11-17: |  |  |  |  |  |  |  |
| ResultsArea | ClassResultsScreens.kt | The class's results for its teachers and those who manage or view classes: |  |  |  |  |  |  |  |
| markLine | ClassResultsScreens.kt | A mark, with who gave it and when. |  |  |  |  |  |  |  |
| standingOf | ClassResultsScreens.kt | What the student may sit of [partId] and what is missing, judged by what they can see of their own record. |  |  |  |  |  |  |  |
| workRows | ClassResultsScreens.kt | A piece of work given, with who gave it and when, what to do and by when; |  |  |  |  |  |  |  |
| ClassRulesArea | ClassRules.kt | The class's rules, each opened to read (and confirm, when it asks); |  |  |  |  |  |  |  |
| AttendanceImportPage | ClassSessions.kt | Bringing in attendance kept elsewhere (owner, 2026-12-03), as smart as the other imports: |  | yes |  |  |  |  |  |
| GiveParticipationPage | ClassSessions.kt | Participation given for many days at once (owner, 2026-12-05: |  | yes |  |  |  |  |  |
| LeftPage | ClassSessions.kt | The day a student left the class, chosen; |  | yes |  |  |  |  |  |
| SessionPage | ClassSessions.kt | One session, as a list (owner's hard rule: |  | yes | yes |  |  |  |  |
| SessionsArea | ClassSessions.kt | A class's sessions, newest first, each with how many were present; |  | yes |  |  |  |  |  |
| StudentAttendancePage | ClassSessions.kt | One student's days, newest first: |  | yes |  |  |  |  |  |
| StudentsPage | ClassSessions.kt | The students: |  | yes | yes |  |  |  |  |
| TeacherAttendanceArea | ClassSessions.kt | The teachers' attendance of a class (owner, 2026-12-07): |  | yes |  |  |  |  |  |
| TeacherImportPage | ClassSessions.kt | Bringing in the teachers' attendance kept elsewhere (owner, 2026-12-07: |  | yes |  |  |  |  |  |
| ClassSetupPage | ClassSetup.kt | The set-up as a short page of parts (as a group's is), so no page is crowded: |  | yes | yes |  |  |  |  |
| NextTermPage | ClassTerms.kt | The next term begun: |  |  |  |  |  |  |  |
| TermPage | ClassTerms.kt | One term: |  |  |  |  |  |  |  |
| TermsArea | ClassTerms.kt | A class's terms (owner, 2026-12-03: |  |  |  |  |  |  |  |
| TestPage | ClassTests.kt | One test, as a list (owner's hard rule: |  | yes |  |  |  |  |  |
| TestsArea | ClassTests.kt | A class's work (owner, 2026-12-02): |  | yes |  |  |  |  |  |
| ClassArea | ClassesArea.kt | One class, as this person may see it: | yes | yes |  |  |  | approved for testing |  |
| ClassesList | ClassesArea.kt | The classes, and the one open (see [ClassesArea]). |  | yes |  |  |  |  |  |
| LinkPage | ClassesArea.kt | The class's online link: |  | yes |  |  |  |  |  |

## members (34)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AnswerGroupSetupScreen | AnswerGroupScreens.kt | One group by answers, set up directly (owner, 2026-12-02: |  |  | yes |  |  |  |  |
| KeepAnswerGroupScreen | AnswerGroupScreens.kt | Keeping a filter as a group that fills itself from answers (owner, 2026-12-02): |  |  |  |  |  |  |  |
| ApplicationScreen | ApplicationsScreen.kt | One application in full: |  |  | yes |  |  |  |  |
| ApplicationsScreen | ApplicationsScreen.kt | New members waiting for approval (owner, 2026-12-02: |  |  | yes |  |  |  |  |
| ConnectionPage | ConnectionScreens.kt | A connection set up (those who manage the organisation): |  |  |  |  |  |  |  |
| MatchPage | ConnectionScreens.kt | Which member question each field the source sends fills (those who set up members): |  |  |  |  |  |  |  |
| ColumnsPage | ExportScreens.kt |  |  |  |  |  |  |  |  |
| ExportScreen | ExportScreens.kt | Exporting members in a few clear choices, each a button saying what is chosen now, so one tap on Export works straight away: | yes |  | yes |  |  |  |  |
| PeoplePage | ExportScreens.kt | Everyone in the export, ticked; |  |  |  |  |  |  |  |
| RowFixPage | ImportFix.kt | One row of the table as a small form: |  |  |  |  |  |  |  |
| ImportScreen | ImportScreen.kt | Importing members from a spreadsheet: |  | yes | yes |  |  |  |  |
| CheckMemberPage | MemberCard.kt | Checking a member card (owner, 2026-12-18), for those who see the members list: |  | yes | yes |  |  |  |  |
| MemberCardDesignPage | MemberCard.kt | How the organisation's member card looks (owner, 2026-12-20): | yes | yes | yes |  |  |  |  |
| ConditionPage | MemberFilterScreens.kt | One condition, asked by the question's kind of answer. |  |  |  |  |  |  |  |
| MemberFilterPage | MemberFilterScreens.kt | Choosing which members to show (or export): |  |  | yes |  |  |  |  |
| GiveAccessScreen | MembersScreens.kt | Giving app access to many members at once (the ones the members list shows, with its filter): |  | yes |  |  |  |  |  |
| MemberDetailsScreen | MembersScreens.kt | One member's details. |  | yes | yes |  |  |  |  |
| MemberEditScreen | MembersScreens.kt | Adding a member ([existing] null) or changing one. |  | yes | yes |  |  |  |  |
| MembersListScreen | MembersScreens.kt | The members register: |  | yes | yes |  |  |  |  |
| memberRow | MembersScreens.kt |  |  | yes |  |  |  |  |  |
| FieldEditScreen | MembersSetup.kt | Adding a field ([existing] null) or changing one. |  |  | yes |  |  |  |  |
| MembersSetupScreen | MembersSetup.kt | Setting up the members register: |  |  | yes |  |  |  |  |
| MyDetailsArea | MyDetails.kt | "My details" (from the Menu): |  | yes |  |  |  |  |  |
| RequestsScreen | MyDetails.kt | Suggestions waiting for approval, each with the member, what would change ("from → to") and Approve or Reject. |  | yes | yes |  |  |  |  |
| MyPhotoPage | Photos.kt | "My photo": |  |  |  |  |  |  |  |
| SameInGroupsDialog | SameInGroups.kt | Before a member is added (owner, 2026-12-03): |  |  |  |  |  |  |  |
| EntryPage | ServiceScreens.kt | Earlier service entered by hand: | yes |  | yes |  | yes |  |  |
| LetterLookPage | ServiceScreens.kt | How letters look: |  |  |  |  |  |  |  |
| LetterPage | ServiceScreens.kt | Writing a reference letter: |  |  |  |  |  |  |  |
| ServiceArea | ServiceScreens.kt | A member's service record (from their page): |  |  |  |  |  |  |  |
| SetAnswerScreen | SetAnswerScreen.kt | Setting one answer for many members at once (the members the list shows, with its filter): |  |  | yes |  |  |  |  |
| SignaturesArea | SignatureScreens.kt | Signatures, for those who approve them (Menu): |  | yes |  |  |  |  |  |
| SkillPage | Skills.kt | One skill on its own page: |  |  |  |  |  |  |  |
| SkillSearchArea | Skills.kt | Finding people by a skill (those who see members' details, or every member where the organisation allows it): |  |  |  |  |  |  |  |

## meetings (19)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| GroupAttendancePage | AttendanceScreens.kt | A group's attendance. |  |  | yes |  |  |  |  |
| MyAttendanceArea | AttendanceScreens.kt | Menu, My attendance: |  |  |  |  |  |  |  |
| LiveMeetingArea | LiveMeeting.kt | A meeting held live in the app (owner, 2026-10-27). |  | yes |  |  |  |  |  |
| VoteSetupPage | LiveMeeting.kt | Opening a vote: |  | yes |  |  |  |  |  |
| MeetingImportsPage | MeetingsImportScreens.kt | The imports done, newest first, each undone together (asked again first). |  | yes | yes |  |  |  |  |
| MeetingsImportPage | MeetingsImportScreens.kt | Importing a group's past meetings (owner, 2026-11-08), with the same steps as the other imports: |  | yes | yes |  |  |  |  |
| CancelPage | MeetingsScreens.kt | Calling off a planned meeting: |  | yes |  |  |  |  |  |
| CorrectionPage | MeetingsScreens.kt | Asking for a correction to a meeting not yet approved, in one's own name. |  | yes |  |  |  |  |  |
| DecisionPage | MeetingsScreens.kt | One decision: |  | yes |  |  |  |  |  |
| DiscussedPage | MeetingsScreens.kt |  |  | yes |  |  |  |  |  |
| MeetingPage | MeetingsScreens.kt | A meeting's form ("Change this meeting"): |  | yes | yes |  |  |  |  |
| MeetingView | MeetingsScreens.kt | A meeting's page, the same for everyone who sees it: |  | yes | yes | yes |  |  | each committee approving on its own: shown, not yet required |
| MeetingsArea | MeetingsScreens.kt | A group's meetings, for those who see its work: |  | yes |  |  |  |  |  |
| NoticeView | MeetingsScreens.kt | A notice not yet out to the group, for its planners and chairs: |  | yes |  |  |  |  |  |
| SharedMeetingPage | MeetingsScreens.kt | One shared meeting, read only: |  | yes |  |  |  |  |  |
| SharedMeetingsArea | MeetingsScreens.kt | A group's meetings as those outside it see them: |  | yes |  |  |  |  |  |
| row | MeetingsScreens.kt |  |  | yes | yes | yes |  |  |  |
| MinutesPage | MinutesScreens.kt | A meeting's minutes as written by the template (or any report: |  | yes | yes |  |  |  |  |
| MinutesTemplateArea | MinutesScreens.kt | Setting up how a group's minutes are written, as a short page of its parts (owner, 2026-10-27, like the activity report): |  | yes |  |  |  |  |  |

## home (17)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AppUpdatesPage | AppUpdatesPage.kt | Settings, App updates. | yes |  |  |  |  |  |  |
| ClearTestsPage | ClearTestsScreen.kt | Clearing test entries (owner, 2026-10-27, 2026-11-03 and 2026-11-08): |  | yes | yes |  |  |  |  |
| DeleteRecordsScreen | ClearTestsScreen.kt | Deleting records after real use (owner, 2026-12-06: |  | yes |  |  |  |  |  |
| FeaturesScreen | HomeScreens.kt | The organisation's features (Menu -> Features, for people who manage the organisation): |  | yes |  |  |  |  |  |
| MenuScreen | HomeScreens.kt | The Menu of the organisations list (before an organisation is open): |  | yes | yes |  |  |  |  |
| MyOrganisationsScreen | HomeScreens.kt | The organisations that have registered this person's email. |  | yes | yes |  |  |  |  |
| OrganisationHomeScreen | HomeScreens.kt | Inside one organisation. | yes | yes | yes |  | yes | approved for testing |  |
| SettingsScreen | HomeScreens.kt | The person's own settings on this phone, in sections that grow with the app: | yes | yes | yes |  |  |  |  |
| InboxPage | MainSections.kt | Inbox: | yes | yes | yes |  | yes | approved for testing |  |
| MePage | MainSections.kt | Me (redesign, 2026-12-20, settings grouped as Telegram's, as the owner asked): | yes | yes | yes |  | yes | approved for testing |  |
| OrgSettingsPage | MainSections.kt | The organisation's settings (redesign stage 2, approved design 15), only what this person may change, grouped: | yes | yes | yes |  | yes | approved for testing |  |
| ToolsPage | MainSections.kt | Tools: | yes | yes | yes |  | yes | approved for testing |  |
| OrgProfileEditPage | OrgProfileScreens.kt | Changing the profile: | yes |  |  |  |  |  |  |
| OrgProfilePage | OrgProfileScreens.kt |  | yes |  | yes |  |  |  |  |
| HomeArrangePage | SettingsPages.kt | Settings, Arrange Home: |  | yes | yes |  |  |  |  |
| NotificationChoicesPage | SettingsPages.kt | Settings, Notifications (owner, 2026-11-11): |  | yes | yes |  |  |  |  |
| SharePlacePage | SharePlacePage.kt | Asked when text, a document or a link is shared into the app (owner, 2026-12-05): |  |  | yes |  |  |  |  |

## reports (17)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AnnualReportArea | AnnualReportArea.kt |  |  | yes |  |  |  |  |  |
| ChooseLoading | AnnualReportArea.kt | "Choose what goes in" while its records are being read (or could not be). |  | yes |  |  |  |  |  |
| FormatPage | AnnualReportArea.kt | The format: |  | yes |  |  |  |  |  |
| PastePage | AnnualReportArea.kt | Starting the format from the ministry's headings, pasted one per line. |  | yes |  |  |  |  |  |
| ReportDesignPage | AnnualReportArea.kt | How the official annual report's pages look (owner, 2026-12-20): |  | yes |  |  |  |  |  |
| ReportPage | AnnualReportArea.kt | One year's report: |  | yes | yes |  |  |  |  |
| SectionFormatPage | AnnualReportArea.kt | Adding or changing a section: |  | yes |  |  |  |  |  |
| SectionPage | AnnualReportArea.kt | One section: |  | yes | yes |  |  |  |  |
| YearsPage | AnnualReportArea.kt | Every year's report, newest first; |  | yes |  |  |  |  |  |
| CategoriesPage | ChooseWhatGoesIn.kt | The categories in the report's order: |  | yes |  |  |  |  |  |
| CategoryNamePage | ChooseWhatGoesIn.kt | Naming a new category, or renaming one. |  | yes |  |  |  |  |  |
| JoinPage | ChooseWhatGoesIn.kt | Joining several items under one category into one point of the report, by name (owner, 2026-11-16: |  | yes |  |  |  |  |  |
| Overview | ChooseWhatGoesIn.kt | The categories, the items under each, those left out and those still to sort; |  | yes |  |  |  |  |  |
| SentencePage | ChooseWhatGoesIn.kt | One sentence of the report, to edit (as the activities quick report is edited). |  | yes |  |  |  |  |  |
| SortPage | ChooseWhatGoesIn.kt | One item at a time: |  | yes |  |  |  |  |  |
| TickItemsPage | ChooseWhatGoesIn.kt | Ticking several items, then "Put the ticked under" one category, Leave out or a new category, in one step (owner, 2026-11-03); |  | yes |  |  |  |  |  |
| TickPage | ChooseWhatGoesIn.kt | A page of things to tick in or out of the report, and choices of how it is grouped; |  | yes |  |  |  |  |  |

## activities (14)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| ActivitiesListScreen | ActivitiesScreens.kt | The activity log: |  | yes | yes |  |  |  |  |
| ActivityDetailsScreen | ActivitiesScreens.kt | Everything recorded about one activity, each part read as one line; |  | yes | yes |  |  |  |  |
| ActivityEditScreen | ActivitiesScreens.kt | Recording an activity ([start] id empty) or changing one, mostly by choosing: |  | yes | yes |  |  |  |  |
| ActivitySetupScreen | ActivitiesScreens.kt | Setting up activities (activities.setup): |  | yes | yes |  |  |  |  |
| DoorCounterPage | ActivitiesScreens.kt | Counting people at the door (owner, 2026-11-16: |  | yes |  |  |  |  |  |
| MemberPickPage | ActivitiesScreens.kt | Choosing who took part, in the order people are usually picked: |  | yes |  |  |  |  |  |
| PastGuestsPage | ActivitiesScreens.kt | "Bring in past guests" (owner, 2026-12-01): |  | yes | yes |  |  |  |  |
| ActivityExportPage | ActivityExport.kt | Exporting activities as the members export does (owner, 2026-11-16): |  |  |  |  |  |  |  |
| ActivityFilterPage | ActivityFilterPage.kt | Choosing which activities the list shows, as the members and entries filters do (owner, 2026-11-16): |  |  |  |  |  |  |  |
| ActivityImportScreen | ActivityImportScreen.kt | Importing activities from a spreadsheet (turned on in Set up activities): |  | yes | yes |  |  |  |  |
| names | ActivityImportScreen.kt |  |  | yes | yes |  |  |  |  |
| PartnerNamesPage | PartnerNamesPage.kt | Partner names written differently for one partner (owner, 2026-11-16: |  |  |  |  |  |  |  |
| PartPage | ReportScreen.kt | One part of the report: |  |  |  |  |  |  |  |
| ReportScreen | ReportScreen.kt | Making an activities report, a quick summary for any period or purpose (a quarter, a donor, one partner): |  |  | yes |  |  |  |  |

## people (14)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| EveryoneScreen | PeopleArea.kt |  |  | yes | yes |  |  |  |  |
| PeopleArea | PeopleArea.kt | People (owner, 2026-12-01: |  | yes |  |  |  |  |  |
| PersonFormScreen | PeopleArea.kt | The one form for a person, for both screens above: |  | yes |  |  |  |  |  |
| PersonScreen | PeopleArea.kt | One person in one view: |  | yes | yes |  |  |  |  |
| RolePersonScreen | PeopleArea.kt | One person's place in a role: |  | yes | yes |  |  |  |  |
| RoleSetupScreen | PeopleArea.kt | One role's set up: |  | yes |  |  |  |  |  |
| RolesSetupScreen | PeopleArea.kt | The organisation's roles, each opening its own set up, and adding a role. |  | yes | yes |  |  |  |  |
| SamePairScreen | PeopleArea.kt | Two records that may be one person (owner, 2026-12-03: |  | yes |  |  |  |  |  |
| TwiceScreen | PeopleArea.kt | Records that may be one person, each pair said in one line ("Ahmed Ali (Guests) and Ahmed Ali (Paid or paying)"). |  | yes |  |  |  |  |  |
| row | PeopleArea.kt |  |  | yes | yes | yes |  |  |  |
| takenFrom | PeopleArea.kt |  |  | yes |  |  |  |  |  |
| told | PeopleArea.kt |  |  | yes |  |  |  |  |  |
| PersonFindPage | PersonSearch.kt | Finding someone to add, or adding someone new (owner, 2026-12-06). |  | yes |  |  |  |  |  |
| QuestionsScreen | QuestionsScreen.kt | Every question about people on one screen (owner, 2026-12-01): |  |  | yes |  |  |  |  |

## policies (13)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AcksPage | PoliciesArea.kt | Who has confirmed the version in force, and who confirmed only an earlier one. |  | yes |  |  |  |  |  |
| InvitedPolicy | PoliciesArea.kt | A policy this person is asked to comment on but does not otherwise read (a draft, not published yet), read live by its id; |  | yes |  |  |  |  |  |
| PartEditPage | PoliciesArea.kt | One part's own lines changed, or a new part written to go after it ([adding]). |  | yes |  |  |  |  |  |
| PoliciesArea | PoliciesArea.kt | The organisation's policies, or one group's rules and procedures when [group] is given (owner, 2026-11-17). |  | yes |  |  |  |  |  |
| PolicyArea | PoliciesArea.kt | One policy: |  | yes |  |  |  |  |  |
| PolicyDetailsPage | PoliciesArea.kt | A new policy, or its details: |  | yes |  |  |  |  |  |
| PolicyPastePage | PoliciesArea.kt | The whole text pasted (written in a document first), with how it was read, before it is saved as the draft. |  | yes |  |  |  |  |  |
| PolicyPublishPage | PoliciesArea.kt | Publishing the draft as the next version: |  | yes |  |  |  |  |  |
| VersionsPage | PoliciesArea.kt | The versions published, newest first; |  | yes |  |  |  |  |  |
| talkWords | PoliciesArea.kt |  |  | yes |  |  |  |  |  |
| CommentWritePage | PolicyComments.kt | Writing a comment, an answer or a change: |  |  |  |  |  |  |  |
| OpenForCommentsPage | PolicyComments.kt | Who may comment: |  |  |  |  |  |  |  |
| PolicyCommentsPage | PolicyComments.kt | The comments on [p], newest conversation last, each with its answers. |  |  |  |  |  |  |  |

## access (13)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AccessEditScreen | AccessScreens.kt | Adding a person ([existing] is null) or changing someone's access. | yes | yes | yes |  | yes | approved for testing |  |
| AccessListScreen | AccessScreens.kt | Everyone who may use the app in this organisation, and a way to add someone. | yes | yes | yes |  |  |  |  |
| row | AccessScreens.kt |  |  | yes | yes | yes |  |  |  |
| GroupsArea | GroupsArea.kt | Groups (Home -> Committees and teams): |  | yes |  |  |  |  |  |
| GroupPage | GroupsScreens.kt | A group's set-up form, for those who may change it (or add one): |  | yes | yes |  |  |  |  |
| GroupPeoplePage | GroupsScreens.kt | Who is in a group, each with their place in it ("Ali Sameem, Naibu raees"). |  | yes |  |  |  |  |  |
| GroupPositionPage | GroupsScreens.kt | A position inside a group: |  | yes |  |  |  |  |  |
| GroupView | GroupsScreens.kt | A group's page, the same for everyone: |  | yes | yes | yes |  |  |  |
| GroupsScreen | GroupsScreens.kt | The organisation's groups as a ladder: |  | yes | yes |  |  |  |  |
| PositionEditScreen | PositionsScreens.kt | Adding a position ([existing] null) or changing one: | yes |  | yes |  |  | approved for testing |  |
| PositionsScreen | PositionsScreens.kt | The organisation's positions, each a button with its permissions and how many people hold it. |  |  | yes |  |  |  |  |
| PermissionPeopleScreen | WhoCanScreen.kt | One permission and everyone with access, each a checkbox: |  | yes | yes |  |  |  |  |
| WhoCanScreen | WhoCanScreen.kt | "Who can do what": |  | yes | yes |  |  |  |  |

## tasks (7)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| AnswerPage | TasksArea.kt | A receiver's answer that needs words: |  |  | yes |  |  |  |  |
| DecidePage | TasksArea.kt | The giver deciding one person's part: |  |  |  |  |  |  |  |
| GiveTaskPage | TasksArea.kt | Giving a task (or changing [changing]): |  |  |  |  |  |  |  |
| OverviewPage | TasksArea.kt | The supervisor's overview: |  |  |  |  |  |  |  |
| TaskListPage | TasksArea.kt | The tasks list: |  |  | yes |  |  |  |  |
| TaskPage | TasksArea.kt | One task: |  |  | yes |  |  |  |  |
| TasksArea | TasksArea.kt | Tasks (owner, 2026-12-18), as work is given and followed in offices, ministries and schools: |  |  |  |  |  |  |  |

## notes (7)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| ChangesPage | NotesArea.kt | A post's changes, newest first: |  | yes |  |  |  |  |  |
| NoteFormPage | NotesArea.kt | Writing a note, or changing one ([existing]): |  | yes |  |  |  |  |  |
| NoteOpen | NotesArea.kt | One note open, live: |  | yes | yes |  |  |  |  |
| NotesPlace | NotesArea.kt | The notes kept in one place ([where]: |  | yes |  |  |  |  |  |
| ParagraphPage | NotesArea.kt | One paragraph changed on its own: |  | yes |  |  |  |  |  |
| ShareToGroupPage | NotesArea.kt | Choosing a group to give a copy of a post ([name]) to: |  | yes |  |  |  |  |  |
| PostsImportPage | PostsImportPage.kt | Bringing posts kept elsewhere into a group as its quiet posts (owner, 2026-12-05): |  | yes |  |  |  |  |  |

## notices (7)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| NoticeRespondPage | NoticeResponses.kt | Sending or changing one's own response: | yes |  | yes |  | yes |  |  |
| ResponsePage | NoticeResponses.kt | One person's response, for whoever posted: |  |  | yes |  |  |  |  |
| NoticeBoardPage | NoticesArea.kt | The board: |  | yes |  |  |  |  |  |
| NoticeFormPage | NoticesArea.kt | Posting a notice, or changing one ([existing]): |  | yes |  |  |  |  |  |
| NoticePage | NoticesArea.kt | One notice: |  | yes |  |  |  |  |  |
| NoticesArea | NoticesArea.kt | The notice board for [actor] ([myName]: |  | yes |  |  |  |  | comments rows on notices themselves (policies done) |
| RespondArea | NoticesArea.kt | Writing one's own response to [n]: |  | yes |  |  |  |  |  |

## shared (5)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| ChoicePage | Choices.kt | Choosing from a long list on its own page: |  | yes | yes |  |  |  |  |
| SearchMultiChoice | Choices.kt | Ticking several from a long list (people, most often): |  | yes |  |  |  |  |  |
| SearchOneChoice | Choices.kt | Choosing one from a long list by searching: |  | yes |  |  |  |  |  |
| UnsavedChangesPage | Unsaved.kt | Asked when leaving a set-up with changes not saved (owner, 2026-12-02: |  |  |  |  |  |  |  |
| WritingHelpPage | WritingHelp.kt | How to write it, with examples anyone can follow (owner, 2026-12-06: |  |  |  |  |  |  |  |

## certificates (5)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| CertificateLookPage | CertificateScreens.kt | How certificates look and who signs them (owner, 2026-12-18): |  | yes | yes |  |  |  |  |
| CertificatePage | CertificateScreens.kt | One certificate as given: |  | yes | yes |  |  |  |  |
| CertificatesArea | CertificateScreens.kt | Certificates for every member, from the Menu: |  | yes |  |  |  |  |  |
| CheckPage | CertificateScreens.kt | Checking a certificate by its number (as printed on it): |  | yes |  |  |  |  |  |
| GiveCertificatePage | CertificateScreens.kt | Giving a certificate to [names] (one person, or several together), as a ministry or school does: |  | yes | yes |  |  |  |  |

## fees (5)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| FeeEditPage | FeesArea.kt |  |  |  | yes |  |  |  |  |
| FeeSetupPage | FeesArea.kt |  |  |  |  |  |  |  |  |
| FeesListPage | FeesArea.kt |  |  |  | yes |  |  |  |  |
| MemberFeesPage | FeesArea.kt |  |  |  | yes |  |  |  |  |
| RecordPaymentPage | FeesArea.kt |  |  |  | yes |  |  |  |  |

## welcome (4)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| OrgRequestAnswer | OrgRequestScreens.kt |  |  |  | yes |  |  |  |  |
| OrgRequestArea | OrgRequestScreens.kt | Signed in, in no organisation yet, asking to register one: |  |  |  |  |  |  |  |
| OrgRequestForm | OrgRequestScreens.kt |  |  |  |  |  |  |  |  |
| WelcomeScreen | WelcomeScreen.kt | First screen: |  |  | yes | yes |  |  |  |

## platform (3)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| PlatformAdminsScreen | PlatformAdmins.kt | The platform admins: |  |  | yes |  |  |  |  |
| OrganisationPage | PlatformScreen.kt | One organisation's page, in sections: |  |  |  |  |  |  |  |
| PlatformScreen | PlatformScreen.kt | The platform admin's area (owner, 2026-11-17: |  |  | yes |  |  |  |  |

## documents (2)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| LookArea | Designer.kt | The organisation's look, live (opened from the Menu by those who run the organisation). |  |  |  |  |  |  |  |
| LookPage | Designer.kt | The organisation's look (owner, 2026-12-18), for those who run it: |  |  | yes |  |  | approved for testing |  |

## account (1)

| Screen | File | What it is | Redesigned | Changed | Tested | Large text | Pictures | Reviewer | Open |
|---|---|---|---|---|---|---|---|---|---|
| ConfirmEmailScreen | AccountScreens.kt | After creating an email account: |  |  | yes |  |  |  |  |

