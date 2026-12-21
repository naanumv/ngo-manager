# NGO Manager - every screen

A living list (docs/DESIGN_SYSTEM.md, section 12): every function in the app that draws a page, by area, made from the
code by a script (tools/screens.py in the workspace) so none is missed; dialogs and states belong to their page.
Kept up to date at each area's pass. Columns: Redesigned = brought up to the design rules; Tested = a test opens it
(its name is in a test); Pictures = in the reviewer's pictures; Reviewer = approved for testing, or accepted after the
owner's real-phone recording; Path and Who = how to reach it and who sees it, filled in during its area's pass.

Total: 285 screens in 20 areas; 20 redesigned, 98 tested, 10 approved for testing by the reviewer, 0 accepted.

## finance (52)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| BankHolderPage | BankRoles.kt | Someone in a bank role: |  |  |  |  | |
| BankRolesPage | BankRoles.kt | The people in each bank role, each opening to change; |  | yes |  |  | |
| BankRulePage | BankRoles.kt | The decision's rule, said as a reminder on payments ("At least 2 approvers besides the one who makes it"). |  |  |  |  | |
| BudgetEditPage | BudgetScreens.kt | Adding or changing a budget, in parts like Set up a group (owner, 2026-11-08): |  | yes |  |  | |
| BudgetPage | BudgetScreens.kt | One budget: |  | yes |  |  | |
| BudgetYearPage | BudgetScreens.kt | Every budget of a year, with what was planned, spent and left and the money raised for it, and the totals (owner, 2026-11-01): |  |  |  |  | |
| BudgetsPage | BudgetScreens.kt | The budgets, open ones first, each with what is planned, spent and left; |  |  |  |  | |
| DecisionPickPage | BudgetScreens.kt | Choosing the meeting decision that approved a budget: |  |  |  |  | |
| EventNamePickPage | BudgetScreens.kt | Choosing an event name already in the books to make a budget of (owner, 2026-11-08): |  |  |  |  | |
| LinkEntriesPage | BudgetScreens.kt | Linking the payments a filter shows to a budget at once (owner, 2026-11-01: |  | yes |  |  | |
| MovePage | BudgetScreens.kt | Moving money from one line of a budget to another, with why (kept with the budget and in the history). |  |  |  |  | |
| PlacePaymentsPage | BudgetScreens.kt | Putting a budget's payments that are on no line on their lines in one step (owner, 2026-11-03: |  | yes |  |  | |
| PlanSuggestionsPage | BudgetScreens.kt | Finance, Budgets, "Plan 2027": |  | yes |  |  | |
| BudgetsImportPage | BudgetsImportScreen.kt | Importing budgets (owner, 2026-11-10), chosen on the import page, with the same steps as the other imports: |  | yes |  |  | |
| ContactEditPage | ContactScreens.kt | Correcting one contact: |  | yes |  |  | |
| ContactPage | ContactScreens.kt | Choosing who was paid (or who paid): |  | yes |  |  | |
| ContactsPage | ContactScreens.kt | Finance -> Contacts: |  |  |  |  | |
| MemberChoicePage | ContactScreens.kt | "This is a member": |  |  |  |  | |
| NewContactPage | ContactScreens.kt | Adding someone new: |  |  |  |  | |
| SortContactsPage | ContactScreens.kt | "Which of your contacts are people?" (owner, 2026-12-01): |  | yes |  |  | |
| CoverPage | EntryForm.kt | Covering a part bigger than its line has left from the budget's other lines, as professional budgets do (a virement): |  |  |  |  | |
| EntryForm | EntryForm.kt | Recording money in, money out, a transfer or a refund (or changing one). |  |  |  |  | |
| PurposePage | EntryForm.kt | Choosing the event or project a line was for (a budget, one named before, a new one typed, or none), or its label. |  |  |  |  | |
| EntriesPage | EntryScreens.kt | Every entry the filter lets through, each said as one sentence. |  |  |  |  | |
| EntryFilterPage | EntryScreens.kt | The filter's own page: |  |  |  |  | |
| EntryPage | EntryScreens.kt | One entry: | yes | yes | yes |  | |
| NotApprovePage | EntryScreens.kt | Not approving an entry, with a short reason for the one who recorded it. |  | yes |  |  | |
| AccountPage | FinanceArea.kt | One account: |  |  |  |  | |
| AttachReceiptPage | FinanceArea.kt | Entries without a receipt, newest first, to attach the shared one to. |  |  |  |  | |
| FinanceArea | FinanceArea.kt | Finance: |  |  |  |  | |
| FinanceHome | FinanceArea.kt | The balances and totals at the top of Finance. | yes | yes | yes | approved for testing | |
| MyMoneyPage | FinanceArea.kt | "Your money entries" (from Home), live: |  | yes |  |  | |
| SharedReceiptPage | FinanceArea.kt | A receipt was shared into the app: |  |  |  |  | |
| FinanceExportPage | FinanceExportPage.kt | Exporting the entries the list shows, as members and activities are exported (owner, 2026-11-16: |  |  |  |  | |
| AccountEditPage | FinanceSetup.kt | Adding or changing an account: |  |  |  |  | |
| ApprovalPage | FinanceSetup.kt | When money out, money in or transfers need approval: |  |  |  |  | |
| BillRulePage | FinanceSetup.kt | The bill rule (owner, 2026-11-14): |  |  |  |  | |
| FinanceImportPage | FinanceSetup.kt | Importing entries kept before the app (an old cash book) from an Excel or CSV file or pasted rows, step by step like the members import: |  |  |  |  | |
| FinanceQuestionsPage | FinanceSetup.kt | The organisation's own questions on money in and money out (a project code, a receipt number from the shop, "paid by cheque?"...): |  |  |  |  | |
| FinanceSetupArea | FinanceSetup.kt | Set up finance (finance.setup): |  |  |  |  | |
| KindsPage | FinanceSetup.kt | The kinds of income or spending: |  |  |  |  | |
| NewPeoplePage | FinanceSetup.kt | "Which new contacts are people?" on importing money: |  | yes |  |  | |
| ImportsPage | ImportScreens.kt |  |  |  |  |  | |
| UndoImportPage | ImportScreens.kt |  |  |  |  |  | |
| AddPaperPage | Papers.kt | Adding a paper: |  |  |  |  | |
| PaperPage | Papers.kt | One paper: |  |  |  |  | |
| ReceiptFillPage | ReceiptFill.kt | What the receipt says, before anything goes into the form (owner, 2026-11-10: |  |  |  |  | |
| ReceiptPage | Receipts.kt | An entry's receipt: |  |  |  |  | |
| RequestForm | RequestScreens.kt | Asking for money: |  |  |  |  | |
| RequestPage | RequestScreens.kt | One request: |  | yes |  |  | |
| RequestsPage | RequestScreens.kt | Requests, chosen by their state: |  |  |  |  | |
| SummariesPage | Summaries.kt | The published summaries: |  | yes |  |  | |

## classes (48)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| CardDesignPage | CardDesign.kt | A class's report card design, from its settings (owner, 2026-12-18): |  | yes |  |  | |
| CalendarArea | ClassCalendarScreens.kt | The timetable and calendar of one's classes (owner, 2026-12-03: |  |  |  |  | |
| DayPage | ClassCalendarScreens.kt | One day: |  |  |  |  | |
| EntryPage | ClassCalendarScreens.kt | One entry of the academic calendar: | yes | yes | yes |  | |
| MonthPage | ClassCalendarScreens.kt | A month, day by day (owner, 2026-12-06: |  |  |  |  | |
| ChangePage | ClassChanges.kt | One day changed: |  |  |  |  | |
| ChangesArea | ClassChanges.kt | A class's days changed (owner, 2026-12-03: |  |  |  |  | |
| AskExcusePage | ClassExcuses.kt | A student asks to be excused from a coming class (owner, 2026-12-03): |  |  |  |  | |
| ExcusesArea | ClassExcuses.kt | Requests to be excused, for the class's teachers and those who look after it: |  |  |  |  | |
| JoinPage | ClassJoinScreens.kt | Joining this class into another from a day (owner, 2026-12-03: |  |  |  |  | |
| LessonFormPage | ClassLessons.kt | Writing or changing a lesson: |  |  |  |  | |
| LessonPage | ClassLessons.kt | One lesson: |  |  |  |  | |
| LessonsArea | ClassLessons.kt | A class's lesson notes (owner, 2026-12-06): |  |  |  |  | |
| GradesPage | ClassPlan.kt | The grades, highest first: |  |  |  |  | |
| PartPage | ClassPlan.kt | One part of the result: |  |  |  |  | |
| PlacesPage | ClassPlan.kt | Places (owner, 2026-12-03 and 12-16): |  |  |  |  | |
| PlanPage | ClassPlan.kt | A class's assessment plan (owner, 2026-11-17: |  | yes |  |  | |
| AnswerWorkPage | ClassQuestions.kt | A student answers work in the app (owner, 2026-12-02): |  |  |  |  | |
| QuestionPage | ClassQuestions.kt | One question: |  |  |  |  | |
| QuestionsListPage | ClassQuestions.kt | The questions of work answered in the app, as a list (the owner's rule: |  |  |  |  | |
| MemorisedImportPage | ClassRecitation.kt | Bringing in what each student memorised: |  |  |  |  | |
| MemorisedPage | ClassRecitation.kt | How much each student has memorised (owner, 2026-12-03: |  |  |  |  | |
| RecitationStudentPage | ClassRecitation.kt | Examining one student (owner, 2026-12-03): |  |  |  |  | |
| RecitationTestPage | ClassRecitation.kt | A recitation test's students: |  |  |  |  | |
| MyClassPage | ClassResultsScreens.kt | A student's own page (owner, 2026-11-17: |  |  |  |  | |
| ResultsArea | ClassResultsScreens.kt | The class's results for its teachers and those who manage or view classes: |  |  |  |  | |
| markLine | ClassResultsScreens.kt | A mark, with who gave it and when. |  |  |  |  | |
| standingOf | ClassResultsScreens.kt | What the student may sit of [partId] and what is missing, judged by what they can see of their own record. |  |  |  |  | |
| workRows | ClassResultsScreens.kt | A piece of work given, with who gave it and when, what to do and by when; |  |  |  |  | |
| ClassRulesArea | ClassRules.kt | The class's rules, each opened to read (and confirm, when it asks); |  |  |  |  | |
| AttendanceImportPage | ClassSessions.kt | Bringing in attendance kept elsewhere (owner, 2026-12-03), as smart as the other imports: |  |  |  |  | |
| GiveParticipationPage | ClassSessions.kt | Participation given for many days at once (owner, 2026-12-05: |  |  |  |  | |
| LeftPage | ClassSessions.kt | The day a student left the class, chosen; |  |  |  |  | |
| SessionPage | ClassSessions.kt | One session, as a list (owner's hard rule: |  |  |  |  | |
| SessionsArea | ClassSessions.kt | A class's sessions, newest first, each with how many were present; |  |  |  |  | |
| StudentAttendancePage | ClassSessions.kt | One student's days, newest first: |  |  |  |  | |
| StudentsPage | ClassSessions.kt | The students: |  | yes |  |  | |
| TeacherAttendanceArea | ClassSessions.kt | The teachers' attendance of a class (owner, 2026-12-07): |  |  |  |  | |
| TeacherImportPage | ClassSessions.kt | Bringing in the teachers' attendance kept elsewhere (owner, 2026-12-07: |  |  |  |  | |
| ClassSetupPage | ClassSetup.kt | The set-up as a short page of parts (as a group's is), so no page is crowded: |  | yes |  |  | |
| NextTermPage | ClassTerms.kt | The next term begun: |  |  |  |  | |
| TermPage | ClassTerms.kt | One term: |  |  |  |  | |
| TermsArea | ClassTerms.kt | A class's terms (owner, 2026-12-03: |  |  |  |  | |
| TestPage | ClassTests.kt | One test, as a list (owner's hard rule: |  |  |  |  | |
| TestsArea | ClassTests.kt | A class's work (owner, 2026-12-02): |  |  |  |  | |
| ClassArea | ClassesArea.kt | One class, as this person may see it: | yes |  |  | approved for testing | |
| ClassesList | ClassesArea.kt | The classes, and the one open (see [ClassesArea]). |  |  |  |  | |
| LinkPage | ClassesArea.kt | The class's online link: |  |  |  |  | |

## members (34)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AnswerGroupSetupScreen | AnswerGroupScreens.kt | One group by answers, set up directly (owner, 2026-12-02: |  | yes |  |  | |
| KeepAnswerGroupScreen | AnswerGroupScreens.kt | Keeping a filter as a group that fills itself from answers (owner, 2026-12-02): |  |  |  |  | |
| ApplicationScreen | ApplicationsScreen.kt | One application in full: |  | yes |  |  | |
| ApplicationsScreen | ApplicationsScreen.kt | New members waiting for approval (owner, 2026-12-02: |  | yes |  |  | |
| ConnectionPage | ConnectionScreens.kt | A connection set up (those who manage the organisation): |  |  |  |  | |
| MatchPage | ConnectionScreens.kt | Which member question each field the source sends fills (those who set up members): |  |  |  |  | |
| ColumnsPage | ExportScreens.kt |  |  |  |  |  | |
| ExportScreen | ExportScreens.kt | Exporting members in a few clear choices, each a button saying what is chosen now, so one tap on Export works straight away: | yes | yes |  |  | |
| PeoplePage | ExportScreens.kt | Everyone in the export, ticked; |  |  |  |  | |
| RowFixPage | ImportFix.kt | One row of the table as a small form: |  |  |  |  | |
| ImportScreen | ImportScreen.kt | Importing members from a spreadsheet: |  | yes |  |  | |
| CheckMemberPage | MemberCard.kt | Checking a member card (owner, 2026-12-18), for those who see the members list: |  | yes |  |  | |
| MemberCardDesignPage | MemberCard.kt | How the organisation's member card looks (owner, 2026-12-20): | yes | yes |  |  | |
| ConditionPage | MemberFilterScreens.kt | One condition, asked by the question's kind of answer. |  |  |  |  | |
| MemberFilterPage | MemberFilterScreens.kt | Choosing which members to show (or export): |  | yes |  |  | |
| GiveAccessScreen | MembersScreens.kt | Giving app access to many members at once (the ones the members list shows, with its filter): |  |  |  |  | |
| MemberDetailsScreen | MembersScreens.kt | One member's details. |  | yes |  |  | |
| MemberEditScreen | MembersScreens.kt | Adding a member ([existing] null) or changing one. |  | yes |  |  | |
| MembersListScreen | MembersScreens.kt | The members register: |  | yes |  |  | |
| memberRow | MembersScreens.kt |  |  |  |  |  | |
| FieldEditScreen | MembersSetup.kt | Adding a field ([existing] null) or changing one. |  | yes |  |  | |
| MembersSetupScreen | MembersSetup.kt | Setting up the members register: |  | yes |  |  | |
| MyDetailsArea | MyDetails.kt | "My details" (from the Menu): |  |  |  |  | |
| RequestsScreen | MyDetails.kt | Suggestions waiting for approval, each with the member, what would change ("from → to") and Approve or Reject. |  | yes |  |  | |
| MyPhotoPage | Photos.kt | "My photo": |  |  |  |  | |
| SameInGroupsDialog | SameInGroups.kt | Before a member is added (owner, 2026-12-03): |  |  |  |  | |
| EntryPage | ServiceScreens.kt | Earlier service entered by hand: | yes | yes | yes |  | |
| LetterLookPage | ServiceScreens.kt | How letters look: |  |  |  |  | |
| LetterPage | ServiceScreens.kt | Writing a reference letter: |  |  |  |  | |
| ServiceArea | ServiceScreens.kt | A member's service record (from their page): |  |  |  |  | |
| SetAnswerScreen | SetAnswerScreen.kt | Setting one answer for many members at once (the members the list shows, with its filter): |  | yes |  |  | |
| SignaturesArea | SignatureScreens.kt | Signatures, for those who approve them (Menu): |  |  |  |  | |
| SkillPage | Skills.kt | One skill on its own page: |  |  |  |  | |
| SkillSearchArea | Skills.kt | Finding people by a skill (those who see members' details, or every member where the organisation allows it): |  |  |  |  | |

## meetings (18)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| GroupAttendancePage | AttendanceScreens.kt | A group's attendance. |  | yes |  |  | |
| MyAttendanceArea | AttendanceScreens.kt | Menu, My attendance: |  |  |  |  | |
| LiveMeetingArea | LiveMeeting.kt | A meeting held live in the app (owner, 2026-10-27). |  |  |  |  | |
| VoteSetupPage | LiveMeeting.kt | Opening a vote: |  |  |  |  | |
| MeetingImportsPage | MeetingsImportScreens.kt | The imports done, newest first, each undone together (asked again first). |  | yes |  |  | |
| MeetingsImportPage | MeetingsImportScreens.kt | Importing a group's past meetings (owner, 2026-11-08), with the same steps as the other imports: |  | yes |  |  | |
| CancelPage | MeetingsScreens.kt | Calling off a planned meeting: |  |  |  |  | |
| CorrectionPage | MeetingsScreens.kt | Asking for a correction to a meeting not yet approved, in one's own name. |  |  |  |  | |
| DecisionPage | MeetingsScreens.kt | One decision: |  |  |  |  | |
| MeetingPage | MeetingsScreens.kt | A meeting's form ("Change this meeting"): |  |  |  |  | |
| MeetingView | MeetingsScreens.kt | A meeting's page, the same for everyone who sees it: |  |  |  |  | |
| MeetingsArea | MeetingsScreens.kt | A group's meetings, for those who see its work: |  |  |  |  | |
| NoticeView | MeetingsScreens.kt | A notice not yet out to the group, for its planners and chairs: |  |  |  |  | |
| SharedMeetingPage | MeetingsScreens.kt | One shared meeting, read only: |  |  |  |  | |
| SharedMeetingsArea | MeetingsScreens.kt | A group's meetings as those outside it see them: |  |  |  |  | |
| row | MeetingsScreens.kt |  |  | yes |  |  | |
| MinutesPage | MinutesScreens.kt | A meeting's minutes as written by the template (or any report: |  |  |  |  | |
| MinutesTemplateArea | MinutesScreens.kt | Setting up how a group's minutes are written, as a short page of its parts (owner, 2026-10-27, like the activity report): |  |  |  |  | |

## home (17)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AppUpdatesPage | AppUpdatesPage.kt | Settings, App updates. | yes |  |  |  | |
| ClearTestsPage | ClearTestsScreen.kt | Clearing test entries (owner, 2026-10-27, 2026-11-03 and 2026-11-08): |  | yes |  |  | |
| DeleteRecordsScreen | ClearTestsScreen.kt | Deleting records after real use (owner, 2026-12-06: |  |  |  |  | |
| FeaturesScreen | HomeScreens.kt | The organisation's features (Menu -> Features, for people who manage the organisation): |  |  |  |  | |
| MenuScreen | HomeScreens.kt | The Menu of the organisations list (before an organisation is open): |  | yes |  |  | |
| MyOrganisationsScreen | HomeScreens.kt | The organisations that have registered this person's email. |  | yes |  |  | |
| OrganisationHomeScreen | HomeScreens.kt | Inside one organisation. | yes | yes | yes | approved for testing | |
| SettingsScreen | HomeScreens.kt | The person's own settings on this phone, in sections that grow with the app: | yes | yes |  |  | |
| InboxPage | MainSections.kt | Inbox: | yes | yes | yes | approved for testing | |
| MePage | MainSections.kt | Me (redesign, 2026-12-20, settings grouped as Telegram's, as the owner asked): | yes | yes | yes | approved for testing | |
| OrgSettingsPage | MainSections.kt | The organisation's settings (redesign stage 2, approved design 15), only what this person may change, grouped: | yes | yes | yes | approved for testing | |
| ToolsPage | MainSections.kt | Tools: | yes | yes | yes | approved for testing | |
| OrgProfileEditPage | OrgProfileScreens.kt | Changing the profile: | yes |  |  |  | |
| OrgProfilePage | OrgProfileScreens.kt |  | yes | yes |  |  | |
| HomeArrangePage | SettingsPages.kt | Settings, Arrange Home: |  | yes |  |  | |
| NotificationChoicesPage | SettingsPages.kt | Settings, Notifications (owner, 2026-11-11): |  | yes |  |  | |
| SharePlacePage | SharePlacePage.kt | Asked when text, a document or a link is shared into the app (owner, 2026-12-05): |  | yes |  |  | |

## reports (17)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AnnualReportArea | AnnualReportArea.kt |  |  |  |  |  | |
| ChooseLoading | AnnualReportArea.kt | "Choose what goes in" while its records are being read (or could not be). |  |  |  |  | |
| FormatPage | AnnualReportArea.kt | The format: |  |  |  |  | |
| PastePage | AnnualReportArea.kt | Starting the format from the ministry's headings, pasted one per line. |  |  |  |  | |
| ReportDesignPage | AnnualReportArea.kt | How the official annual report's pages look (owner, 2026-12-20): |  |  |  |  | |
| ReportPage | AnnualReportArea.kt | One year's report: |  |  |  |  | |
| SectionFormatPage | AnnualReportArea.kt | Adding or changing a section: |  |  |  |  | |
| SectionPage | AnnualReportArea.kt | One section: |  | yes |  |  | |
| YearsPage | AnnualReportArea.kt | Every year's report, newest first; |  |  |  |  | |
| CategoriesPage | ChooseWhatGoesIn.kt | The categories in the report's order: |  |  |  |  | |
| CategoryNamePage | ChooseWhatGoesIn.kt | Naming a new category, or renaming one. |  |  |  |  | |
| JoinPage | ChooseWhatGoesIn.kt | Joining several items under one category into one point of the report, by name (owner, 2026-11-16: |  |  |  |  | |
| Overview | ChooseWhatGoesIn.kt | The categories, the items under each, those left out and those still to sort; |  |  |  |  | |
| SentencePage | ChooseWhatGoesIn.kt | One sentence of the report, to edit (as the activities quick report is edited). |  |  |  |  | |
| SortPage | ChooseWhatGoesIn.kt | One item at a time: |  |  |  |  | |
| TickItemsPage | ChooseWhatGoesIn.kt | Ticking several items, then "Put the ticked under" one category, Leave out or a new category, in one step (owner, 2026-11-03); |  |  |  |  | |
| TickPage | ChooseWhatGoesIn.kt | A page of things to tick in or out of the report, and choices of how it is grouped; |  |  |  |  | |

## activities (14)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| ActivitiesListScreen | ActivitiesScreens.kt | The activity log: |  | yes |  |  | |
| ActivityDetailsScreen | ActivitiesScreens.kt | Everything recorded about one activity, each part read as one line; |  | yes |  |  | |
| ActivityEditScreen | ActivitiesScreens.kt | Recording an activity ([start] id empty) or changing one, mostly by choosing: |  | yes |  |  | |
| ActivitySetupScreen | ActivitiesScreens.kt | Setting up activities (activities.setup): |  | yes |  |  | |
| DoorCounterPage | ActivitiesScreens.kt | Counting people at the door (owner, 2026-11-16: |  |  |  |  | |
| MemberPickPage | ActivitiesScreens.kt | Choosing who took part, in the order people are usually picked: |  |  |  |  | |
| PastGuestsPage | ActivitiesScreens.kt | "Bring in past guests" (owner, 2026-12-01): |  | yes |  |  | |
| ActivityExportPage | ActivityExport.kt | Exporting activities as the members export does (owner, 2026-11-16): |  |  |  |  | |
| ActivityFilterPage | ActivityFilterPage.kt | Choosing which activities the list shows, as the members and entries filters do (owner, 2026-11-16): |  |  |  |  | |
| ActivityImportScreen | ActivityImportScreen.kt | Importing activities from a spreadsheet (turned on in Set up activities): |  | yes |  |  | |
| names | ActivityImportScreen.kt |  |  | yes |  |  | |
| PartnerNamesPage | PartnerNamesPage.kt | Partner names written differently for one partner (owner, 2026-11-16: |  |  |  |  | |
| PartPage | ReportScreen.kt | One part of the report: |  |  |  |  | |
| ReportScreen | ReportScreen.kt | Making an activities report, a quick summary for any period or purpose (a quarter, a donor, one partner): |  | yes |  |  | |

## people (14)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| EveryoneScreen | PeopleArea.kt |  |  | yes |  |  | |
| PeopleArea | PeopleArea.kt | People (owner, 2026-12-01: |  |  |  |  | |
| PersonFormScreen | PeopleArea.kt | The one form for a person, for both screens above: |  |  |  |  | |
| PersonScreen | PeopleArea.kt | One person in one view: |  | yes |  |  | |
| RolePersonScreen | PeopleArea.kt | One person's place in a role: |  | yes |  |  | |
| RoleSetupScreen | PeopleArea.kt | One role's set up: |  |  |  |  | |
| RolesSetupScreen | PeopleArea.kt | The organisation's roles, each opening its own set up, and adding a role. |  | yes |  |  | |
| SamePairScreen | PeopleArea.kt | Two records that may be one person (owner, 2026-12-03: |  |  |  |  | |
| TwiceScreen | PeopleArea.kt | Records that may be one person, each pair said in one line ("Ahmed Ali (Guests) and Ahmed Ali (Paid or paying)"). |  |  |  |  | |
| row | PeopleArea.kt |  |  | yes |  |  | |
| takenFrom | PeopleArea.kt |  |  |  |  |  | |
| told | PeopleArea.kt |  |  |  |  |  | |
| PersonFindPage | PersonSearch.kt | Finding someone to add, or adding someone new (owner, 2026-12-06). |  |  |  |  | |
| QuestionsScreen | QuestionsScreen.kt | Every question about people on one screen (owner, 2026-12-01): |  | yes |  |  | |

## access (13)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AccessEditScreen | AccessScreens.kt | Adding a person ([existing] is null) or changing someone's access. | yes | yes | yes | approved for testing | |
| AccessListScreen | AccessScreens.kt | Everyone who may use the app in this organisation, and a way to add someone. | yes | yes |  |  | |
| row | AccessScreens.kt |  |  | yes |  |  | |
| GroupsArea | GroupsArea.kt | Groups (Home -> Committees and teams): |  |  |  |  | |
| GroupPage | GroupsScreens.kt | A group's set-up form, for those who may change it (or add one): |  | yes |  |  | |
| GroupPeoplePage | GroupsScreens.kt | Who is in a group, each with their place in it ("Ali Sameem, Naibu raees"). |  |  |  |  | |
| GroupPositionPage | GroupsScreens.kt | A position inside a group: |  |  |  |  | |
| GroupView | GroupsScreens.kt | A group's page, the same for everyone: |  |  |  |  | |
| GroupsScreen | GroupsScreens.kt | The organisation's groups as a ladder: |  | yes |  |  | |
| PositionEditScreen | PositionsScreens.kt | Adding a position ([existing] null) or changing one: | yes | yes |  | approved for testing | |
| PositionsScreen | PositionsScreens.kt | The organisation's positions, each a button with its permissions and how many people hold it. |  | yes |  |  | |
| PermissionPeopleScreen | WhoCanScreen.kt | One permission and everyone with access, each a checkbox: |  | yes |  |  | |
| WhoCanScreen | WhoCanScreen.kt | "Who can do what": |  | yes |  |  | |

## policies (12)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AcksPage | PoliciesArea.kt | Who has confirmed the version in force, and who confirmed only an earlier one. |  |  |  |  | |
| InvitedPolicy | PoliciesArea.kt | A policy this person is asked to comment on but does not otherwise read (a draft, not published yet), read live by its id; |  |  |  |  | |
| PartEditPage | PoliciesArea.kt | One part's own lines changed, or a new part written to go after it ([adding]). |  |  |  |  | |
| PoliciesArea | PoliciesArea.kt | The organisation's policies, or one group's rules and procedures when [group] is given (owner, 2026-11-17). |  |  |  |  | |
| PolicyArea | PoliciesArea.kt | One policy: |  |  |  |  | |
| PolicyDetailsPage | PoliciesArea.kt | A new policy, or its details: |  |  |  |  | |
| PolicyPastePage | PoliciesArea.kt | The whole text pasted (written in a document first), with how it was read, before it is saved as the draft. |  |  |  |  | |
| PolicyPublishPage | PoliciesArea.kt | Publishing the draft as the next version: |  |  |  |  | |
| VersionsPage | PoliciesArea.kt | The versions published, newest first; |  |  |  |  | |
| CommentWritePage | PolicyComments.kt | Writing a comment, an answer or a change: |  |  |  |  | |
| OpenForCommentsPage | PolicyComments.kt | Who may comment: |  |  |  |  | |
| PolicyCommentsPage | PolicyComments.kt | The comments on [p], newest conversation last, each with its answers. |  |  |  |  | |

## tasks (7)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| AnswerPage | TasksArea.kt | A receiver's answer that needs words: |  | yes |  |  | |
| DecidePage | TasksArea.kt | The giver deciding one person's part: |  |  |  |  | |
| GiveTaskPage | TasksArea.kt | Giving a task (or changing [changing]): |  |  |  |  | |
| OverviewPage | TasksArea.kt | The supervisor's overview: |  |  |  |  | |
| TaskListPage | TasksArea.kt | The tasks list: |  | yes |  |  | |
| TaskPage | TasksArea.kt | One task: |  | yes |  |  | |
| TasksArea | TasksArea.kt | Tasks (owner, 2026-12-18), as work is given and followed in offices, ministries and schools: |  |  |  |  | |

## notes (7)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| NoteChangesPage | NotesArea.kt | A group's note's changes, newest first: |  |  |  |  | |
| NoteFormPage | NotesArea.kt | Writing a note, or changing one ([existing]): |  |  |  |  | |
| NoteOpen | NotesArea.kt | One note open, live: |  |  |  |  | |
| NotesPlace | NotesArea.kt | The notes kept in one place ([where]: |  |  |  |  | |
| ParagraphPage | NotesArea.kt | One paragraph changed on its own: |  |  |  |  | |
| ShareToGroupPage | NotesArea.kt | Choosing a group to give a copy of the note to. |  |  |  |  | |
| PostsImportPage | PostsImportPage.kt | Bringing posts kept elsewhere into a group as its quiet posts (owner, 2026-12-05): |  |  |  |  | |

## notices (7)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| NoticeRespondPage | NoticeResponses.kt | Sending or changing one's own response: | yes | yes | yes |  | |
| ResponsePage | NoticeResponses.kt | One person's response, for whoever posted: |  | yes |  |  | |
| NoticeBoardPage | NoticesArea.kt | The board: |  |  |  |  | |
| NoticeFormPage | NoticesArea.kt | Posting a notice, or changing one ([existing]): |  |  |  |  | |
| NoticePage | NoticesArea.kt | One notice: |  |  |  |  | |
| NoticesArea | NoticesArea.kt | The notice board for [actor] ([myName]: |  |  |  |  | |
| RespondArea | NoticesArea.kt | Writing one's own response to [n]: |  |  |  |  | |

## shared (5)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| ChoicePage | Choices.kt | Choosing from a long list on its own page: |  | yes |  |  | |
| SearchMultiChoice | Choices.kt | Ticking several from a long list (people, most often): |  |  |  |  | |
| SearchOneChoice | Choices.kt | Choosing one from a long list by searching: |  |  |  |  | |
| UnsavedChangesPage | Unsaved.kt | Asked when leaving a set-up with changes not saved (owner, 2026-12-02: |  |  |  |  | |
| WritingHelpPage | WritingHelp.kt | How to write it, with examples anyone can follow (owner, 2026-12-06: |  |  |  |  | |

## certificates (5)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| CertificateLookPage | CertificateScreens.kt | How certificates look and who signs them (owner, 2026-12-18): |  | yes |  |  | |
| CertificatePage | CertificateScreens.kt | One certificate as given: |  | yes |  |  | |
| CertificatesArea | CertificateScreens.kt | Certificates for every member, from the Menu: |  |  |  |  | |
| CheckPage | CertificateScreens.kt | Checking a certificate by its number (as printed on it): |  |  |  |  | |
| GiveCertificatePage | CertificateScreens.kt | Giving a certificate to [names] (one person, or several together), as a ministry or school does: |  | yes |  |  | |

## fees (5)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| FeeEditPage | FeesArea.kt |  |  | yes |  |  | |
| FeeSetupPage | FeesArea.kt |  |  |  |  |  | |
| FeesListPage | FeesArea.kt |  |  | yes |  |  | |
| MemberFeesPage | FeesArea.kt |  |  | yes |  |  | |
| RecordPaymentPage | FeesArea.kt |  |  | yes |  |  | |

## welcome (4)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| OrgRequestAnswer | OrgRequestScreens.kt |  |  | yes |  |  | |
| OrgRequestArea | OrgRequestScreens.kt | Signed in, in no organisation yet, asking to register one: |  |  |  |  | |
| OrgRequestForm | OrgRequestScreens.kt |  |  |  |  |  | |
| WelcomeScreen | WelcomeScreen.kt | First screen: |  | yes |  |  | |

## platform (3)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| PlatformAdminsScreen | PlatformAdmins.kt | The platform admins: |  | yes |  |  | |
| OrganisationPage | PlatformScreen.kt | One organisation's page, in sections: |  |  |  |  | |
| PlatformScreen | PlatformScreen.kt | The platform admin's area (owner, 2026-11-17: |  | yes |  |  | |

## documents (2)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| LookArea | Designer.kt | The organisation's look, live (opened from the Menu by those who run the organisation). |  |  |  |  | |
| LookPage | Designer.kt | The organisation's look (owner, 2026-12-18), for those who run it: |  | yes |  | approved for testing | |

## account (1)

| Screen | File | What it is | Redesigned | Tested | Pictures | Reviewer | Path and Who |
|---|---|---|---|---|---|---|---|
| ConfirmEmailScreen | AccountScreens.kt | After creating an email account: |  | yes |  |  | |

