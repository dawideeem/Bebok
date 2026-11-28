# Frontend architecture

## Boundary of the current refactor

`App` remains the application coordinator. It owns session restoration, realtime connections,
API mutations, shared signals, forms and navigation state. Feature screens render that state and
delegate user actions back to the coordinator. The immediate goal is to make every top-level
screen an independent Angular component before moving feature state into dedicated stores or
services.

## Component tree

```text
App
├── AuthScreenComponent
├── AppNavigationComponent
│   └── NotificationCenterComponent
└── workspace
    ├── FeedScreenComponent
    ├── ProfileScreenComponent
    ├── PeopleScreenComponent
    ├── SettingsScreenComponent
    ├── AdminScreenComponent
    └── ChatScreenComponent
        ├── ConversationListComponent
        ├── ChatMessageComponent
        └── ChatComposerComponent
```

## Communication

- Parent-to-child data is passed with Angular signal inputs.
- Child-to-parent actions are emitted as outputs.
- `App` keeps authoritative state for authenticated user, API/realtime data and forms.
- `FeedScreenComponent` receives the shared `postInteractions` template because post comments and
  reactions are still rendered by the same implementation on feed and profile.
- Screen controllers currently receive the `App` instance through the `screenController` input to
  keep the migration behavior-preserving. This is a transitional boundary: new feature state
  should be moved into a feature store/service instead of adding more direct controller calls.
- `AppNavigationComponent` owns no navigation mutations; it emits `panelSelected` and delegates
  notification, sound, push and logout actions to `App`.
- `ChatComposerComponent` owns only presentation state such as focus, expanded actions and emoji
  picker visibility. Message sending, uploads, voice recording and realtime typing remain in `App`.
- `ChatMessageComponent` renders one message and emits profile, metadata, reaction and content-load
  events. It does not perform API calls.

## Screen ownership

| Component                     | Owns                                               | Delegates to `App`                                                     |
| ----------------------------- | -------------------------------------------------- | ---------------------------------------------------------------------- |
| `NotificationCenterComponent` | Notification panel, unread badge and push controls | Notification mutations, sound and push actions                         |
| `FeedScreenComponent`         | Feed composer and post list rendering              | Search, post mutations and post interactions                           |
| `ProfileScreenComponent`      | Own/public profile rendering and profile post list | Profile/status edits, uploads and follow state                         |
| `PeopleScreenComponent`       | Suggestions, search, requests and friends lists    | Search, invites, friend responses and opening chat/profile             |
| `SettingsScreenComponent`     | Theme choices and account/password forms           | Theme persistence and account mutations                                |
| `AdminScreenComponent`        | Admin tabs, user list and post list rendering      | User/post moderation and loading                                       |
| `ChatScreenComponent`         | Selected chat and message scroll element           | Realtime state, history loading, send/upload/voice/reaction operations |
| `ConversationListComponent`   | Conversation list and group form                   | Conversation selection, group creation and social lists                |

`ChatScreenComponent.messageListElement()` exposes the actual message-list element to the shell.
This keeps scroll preservation and loading older messages owned by the chat screen instead of
querying the DOM from unrelated code.

## Feature folders

```text
src/app/
  auth/        authentication screens
  chat/        message/composer components and shared chat UI constants
  navigation/  shell navigation and notification center
  screens/     top-level application panels
```

Every extracted component follows Angular's three-file layout:

```text
feature.component.ts    logic, inputs and outputs
feature.component.html  presentation
feature.component.scss  component-scoped layout/styles
```

Styles that are currently shared by multiple screens remain in `src/styles.scss`; each component
still has its own SCSS entry point so feature-specific styles can move there without editing the
TypeScript component.

`src/styles.scss` is reserved for design tokens, resets, Angular Material/theme overrides and
reusable presentation shared by multiple components, such as avatar, post, presence and form
primitives. A selector that names one screen or one widget belongs in that component's SCSS,
including its responsive rules and keyframes. Selectors for Angular Material internal elements
stay global when component encapsulation cannot reach those internals reliably.

## Migration rules

1. Extract one top-level screen at a time and preserve existing selectors and behavior.
2. Keep API access and authoritative state in `App` until a complete feature store boundary is
   ready.
3. Use inputs for reads and outputs for user actions; do not inject unrelated feature state into a
   child component.
4. Keep child components free of direct HTTP or realtime calls.
5. Reuse visual subcomponents where the same interaction appears on multiple screens.
6. Run the complete frontend test suite after every extracted screen.
7. After the screen templates are separated, replace transitional `screenController` dependencies
   with focused feature stores or typed controller interfaces one feature at a time.

The main `app.html` is now a shell (session gates, navigation, notices, shared post-interaction
template and screen selection). Feature markup must not be added directly back to that file.
