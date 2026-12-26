package io.thernal.otto.features.commands.api.domain.model

enum class CommandName {
    Continue,
    Retry,
    Interrupt,
    Send,
    SwitchAlias,
    NewSession,
    ListSessions,
    Peek,
    History,
    GitStatus,
    RunTests,
    NetbirdLogin,
    MacStatus,
    AddTodo,
    Transcribe,
    Tts,
    Tell,
    OttoHistory,
    OttoInterrupt,
    OttoRenew,
    OttoStatus,
    DeviceRename,
    DeviceAdd,
    DeviceUnpair,
    DeviceForget,
    AgentAnswer,

    /** Answers an open ask: `askId` and one of `optionId`, `text`, `answers` (a list, one per question). */
    AskAnswer,
    AgentClear,
    AgentClose,
    AgentRename,
    AgentKeys,

    /** Types at an agent's terminal, submitting nothing: `sessionId`, `text`, its control characters the keys. */
    AgentInput,

    /** Puts what was uploaded into an agent's prompt, submitting nothing: `sessionId`, `uploadIds`. */
    AgentAttach,

    /** Turns the wheel over an agent's terminal: `sessionId`, `steps`, negative toward older lines. */
    AgentScroll,
    AgentType,
    ScreenWatch,

    /** The lines over a watched terminal's screen: `sessionId`, `lines`; its output is the text with its width. */
    ScreenPast,

    /** What an agent said, whole: `sessionId`, `after?`; its output is the messages. */
    Replies,
    AgentStart,
    HubsList,

    /** The folders in a folder of a computer: `path?`, the home folder when absent. */
    FoldersList,

    /** Searches a computer's closed chats: `q`; its output is the results. */
    ArchiveSearch,

    /** A page of a closed chat: `sessionId`, `before?`; its output is shaped as `History`'s. */
    ArchiveOpen,
    AgreementSet,

    /** What may follow `/` in a session's chat: `sessionId`; its output is the menu. */
    SlashCommands,

    /** Asks another person to a computer: `apiKey`; its output is the invitation. */
    PersonInvite,

    /** Lets in the person whose number the owner compared: `personId`, `number`. */
    PersonAdd,
    PersonRemove,

    /** A command always allowed asks again: `personId`, `command`. */
    PersonStop,

    /** Answers a person's request as it was shown: `requestId`, `digest`, `answer`, `path?`. */
    RequestAnswer,

    /** Takes another person's invitation for a computer: `link`, `name?`; its output is the number to compare. */
    HostJoin,
}
