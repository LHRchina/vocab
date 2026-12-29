import Foundation

struct LocalTerm: Identifiable, Codable {
    let word: String
    var count: Int
    let index: Int
    var id: String { word }
}

extension Episode {
    // A local reading aid. No guessed CEFR labels or machine-generated definitions.
    func terms() -> [LocalTerm] {
        let skip = Set("about after again almost always another around actually because before being between could doing during every everyone everything first going gonna great having hello here's itself little maybe might never other people really right should something sometimes still that's their there there's these thing things think though through today under very wanna we're we've where which while would you're you've yourself english podcast".split(separator: " ").map(String.init))
        var terms = [String: LocalTerm]()
        for (i, cue) in cues.enumerated() {
            let parts = cue.text.lowercased().split { !($0.isASCII && $0.isLetter) && $0 != "'" && $0 != "-" }
            for part in parts where part.count >= 5 {
                let word = String(part).trimmingCharacters(in: CharacterSet(charactersIn: "'-"))
                guard word.count >= 5, !skip.contains(word), !word.contains("'") else { continue }
                terms[word, default: LocalTerm(word: word, count: 0, index: i)].count += 1
            }
        }
        return terms.values.sorted {
            if $0.count != $1.count { return $0.count > $1.count }
            return $0.index == $1.index ? $0.word < $1.word : $0.index < $1.index
        }
    }

    func captions(vtt: Bool, translations: [String]) -> String {
        func stamp(_ value: Double) -> String {
            let ms = Int((min(value, 999_999_999) * 1000).rounded())
            return String(format: "%02d:%02d:%02d%@%03d", ms / 3600000, ms / 60000 % 60,
                          ms / 1000 % 60, vtt ? "." : ",", ms % 1000)
        }
        var text = vtt ? "WEBVTT\n\n" : ""
        for (i, cue) in cues.enumerated() {
            if !vtt { text += "\(i+1)\n" }
            text += "\(stamp(cue.start)) --> \(stamp(cue.end))\n\(cue.text)\n"
            if translations.indices.contains(i) { text += translations[i] + "\n" }
            text += "\n"
        }
        return text
    }
}

struct PracticeItem: Codable {
    let question: String
    let hint: String
    let chinese: String
    let cue: Int?
    init(_ question: String, _ hint: String, _ chinese: String, _ cue: Int? = nil) {
        self.question = question
        self.hint = hint
        self.chinese = chinese
        self.cue = cue
    }
}

struct PracticeSet: Codable {
    let before: [PracticeItem]
    let after: [PracticeItem]

    static func build(_ episode: Episode, _ terms: [LocalTerm]) -> Self {
        let cues = episode.cues
        func at(_ phrase: String) -> Int? {
            cues.firstIndex { $0.text.localizedCaseInsensitiveContains(phrase) }
        }
        let set: Self
        switch episode.key {
        case "podcast_p01":
            set = Self(before: [
                PracticeItem("If you had three free hours every Saturday, what could you do to earn some extra money?", "I could spend those three hours … because …", "假如每周六有三小时空闲，你会做什么来赚外快？"),
                PracticeItem("What do you think a “side hustle” is? How might it fit around a full-time job?", "I think a side hustle is … I could do it after …", "你觉得 side hustle 是什么？它怎么和全职工作兼顾？"),
                PracticeItem("Would you rather sell a product or offer a service? Who would your first customer be?", "I’d rather … My first customer might be …", "你更想卖产品还是提供服务？第一位客户可能是谁？")
            ], after: [
                PracticeItem("What two things should guide your choice of a side hustle, according to the hosts?", "Pick something you enjoy that also fits your lifestyle.", "主持人说，选择副业应该考虑哪两点？", at("fits your lifestyle")),
                PracticeItem("How does Sarah turn her love of drawing into extra income?", "She designs birthday cards for others in her spare time.", "Sarah 如何把画画的爱好变成收入？", at("birthday cards")),
                PracticeItem("Why does the speaker say pet sitting is “right up my alley”? What does that phrase mean?", "The speaker loves animals. The phrase means that something suits your interests or skills very well.", "说话人为什么用 right up my alley 形容照看宠物？这个短语是什么意思？", at("right up my alley")),
                PracticeItem("What did David learn online, and who benefits from it now?", "David learned to code. He now earns money building websites for local businesses.", "David 在网上学了什么？现在谁从这件事中受益？", at("things you can learn online")),
                PracticeItem("Pitch a side hustle to a friend in two sentences. Use “right up my alley” and explain how you’d find clients.", "Tutoring is right up my alley because I love explaining things. I’d post a short sample lesson online to attract students.", "用两句话向朋友介绍副业。用上 right up my alley，并说明怎么找客户。", at("potential clients"))
            ])
        case "ft_cognition":
            set = Self(before: [
                PracticeItem("What unwritten rule at work took you a while to notice?", "Nobody told me that … I noticed it when …", "工作中有什么不成文的规则，是你过了一段时间才发现的？"),
                PracticeItem("Two people have the same job title but earn different salaries. What might explain the gap?", "One possible reason is … Another factor might be …", "职位相同，工资却不同，可能是什么原因？"),
                PracticeItem("If you missed a deadline, would you ask for an extension? What would you say?", "Would it be possible to … ? I could finish by …", "错过截止日期后，你会申请延期吗？你会怎样开口？")
            ], after: [
                PracticeItem("What does the speaker mean when they say employers mistake “fit” for “merit”?", "People who sound or behave like the people in charge can seem more capable, even when their work is no better.", "说话人为什么认为雇主会把合群当成有能力？", at("fit is constantly")),
                PracticeItem("What two alternatives to accepting a zero might a student propose?", "A student could ask for more time or offer to do extra work for credit.", "学生不想直接接受零分，可以提出哪两种补救办法？", at("classic scenario")),
                PracticeItem("How do the unwritten rules in accounting differ from those in television?", "In accounting, formal dress and a serious manner signal that you belong. In TV, the right casual clothes and jokes can matter just as much.", "会计行业与电视行业的不成文规则有何区别？", at("city accounting")),
                PracticeItem("How does a sponsor go beyond what a mentor does? Give one example.", "A mentor offers advice. A sponsor uses their influence, for example by recommending you for a promotion.", "职场中的 sponsor 比 mentor 多做了什么？举一个例子。", at("a mentor takes")),
                PracticeItem("Suggest a way to meet people from different backgrounds. Why might it work better than a networking event?", "I’d join a walking group. Like the fathers in the episode, we’d have something to talk about before anyone asked about our jobs.", "提议一种结识不同背景的人的方式。为什么它可能比社交活动更有效？", at("group of fathers"))
            ])
        case "bbc_news_20261203":
            set = Self(before: [
                PracticeItem("What details would you expect to hear in a short profile of a famous investor?", "I’d listen for how they … and what made them …", "介绍一位知名投资人的短篇报道可能会讲哪些细节？"),
                PracticeItem("What might “due diligence” mean when someone is considering buying a company?", "I think the buyer would first check …", "如果有人考虑收购一家公司，due diligence 可能是什么意思？"),
                PracticeItem("What changes in the presenter’s language or voice could signal the start of a new story?", "I’ll listen for a pause followed by …", "哪些词或语调变化可能提示主持人要切换新闻了？")
            ], after: [
                PracticeItem("What kind of company was Berkshire Hathaway originally? What two very different industries did it later enter?", "It began as a textile company. The report mentions railways and ice cream among its later businesses.", "这家公司最初属于什么行业？后来涉足哪两个差异很大的领域？", at("struggling textile")),
                PracticeItem("What did Buffett call speculation, and what did he prefer?", "He called rapid buying and selling of shares speculation. He preferred long-term investments.", "巴菲特把怎样的交易称为投机？他更喜欢什么方式？", at("long-term investments")),
                PracticeItem("In the interview, what does “due diligence” involve? Give two examples.", "It involves studying a company carefully. The speakers mention looking at its past accounts and checking whether it can set its own prices.", "采访里的 due diligence 具体包括哪些准备工作？举两个例子。", at("due diligence")),
                PracticeItem("Why does the change in the NHS waiting-list policy give Toby’s family hope?", "Adults used to have priority over children. The new policy may give Toby access to a larger pool of donors.", "为什么等候名单规则的调整让 Toby 的家人看到了希望？", at("toby, who")),
                PracticeItem("Retell the actor’s audition story in two sentences. What question changed the outcome?", "The part had already gone to someone else. As he was leaving, the director asked if he could do a posh accent and gave him a screen test.", "用两句话复述演员试镜的故事。哪个问题带来了转机？", at("we cast the corporal"))
            ])
        case "apple-1000806868242":
            set = Self(before: [
                PracticeItem("Think of a talk you still remember. What image or moment stayed with you?", "I still remember the moment when …", "回想一场让你印象深刻的演讲。你记住了哪个画面或瞬间？"),
                PracticeItem("If you had one minute to explain a new product, what would you show first?", "I’d start by showing … so the audience could …", "只有一分钟介绍新产品，你会先展示什么？"),
                PracticeItem("Would you show an audience a mistake you made? Why or why not?", "I would / wouldn’t show … because …", "你会给听众展示自己的失误吗？为什么？")
            ], after: [
                PracticeItem("What is the most direct way to share an idea, according to the speaker?", "Show the audience the idea in action so they can experience it for themselves.", "演讲者认为最直接的传达方式是什么？", at("most direct way")),
                PracticeItem("What is a “through line”, and why does a wonder walk need one?", "It’s the central idea connecting the images. Without it, even a series of impressive pictures can feel boring.", "through line 是什么意思？展示一系列画面时为什么需要它？", at("clear through line")),
                PracticeItem("What did the illustrator show besides his finished drawings? Why was that helpful?", "He showed mistakes and dead ends so listeners could see how he developed the final illustrations.", "插画师除了成品还展示了什么？这样做有什么帮助？", at("finished works")),
                PracticeItem("How did the water filter demonstration move from a problem to a wider message?", "The speaker asked people to imagine having no safe water, showed the filter working, then explained how it could save lives.", "净水器演示怎样从一个具体问题引出更广泛的意义？", at("life without safe drinking water")),
                PracticeItem("Describe a future you want your audience to believe in. How would you make them want it too?", "Imagine getting home in ten minutes by bike. I’d show a safe cycle route and ask what you’d do with the extra hour each day.", "描述一个你希望听众相信的未来。怎样让他们也期待这个未来？", at("bold picture"))
            ])
        default:
            return generate(episode, terms)
        }
        return set.after.allSatisfy { $0.cue != nil } ? set : generate(episode, terms)
    }

    // Keep added episodes offline. Draw listening blanks from different parts of this transcript.
    private static func generate(_ episode: Episode, _ terms: [LocalTerm]) -> Self {
        let title = String(episode.title.prefix(96))
        let preview = terms.first.map {
            "What might “\($0.word)” mean here? What words might you hear with it?"
        } ?? "Which two words do you think you’ll hear together?"
        let before = [
            PracticeItem("What do you expect “\(title)” to be about?", "Judging by the title, I expect to hear about …", "根据标题，你猜这段音频会讲什么？"),
            PracticeItem(preview, "I think I might hear the phrase …", "预测关键词在本期的意思和搭配。"),
            PracticeItem("What is one question you hope the speaker will answer?", "I’d like to find out why …", "你最想听到哪个问题的答案？")
        ]
        var after = [PracticeItem("What is the main idea of “\(title)”? Explain it in one sentence.",
                                  "The main point is that …", "用一句英文概括这段音频。")]
        let cues = episode.cues
        let allowed = Set(terms.map(\.word))
        var taken = Set<Int>()
        var used = Set<String>()
        for fraction in [0.2, 0.53, 0.83] {
            let target = Int(Double(cues.count) * fraction)
            let order = cues.indices.sorted { a,b in
                let x = abs(a - target), y = abs(b - target)
                return x == y ? a < b : x < y
            }
            for i in order where !taken.contains(i) {
                let text = cues[i].text
                guard (16...290).contains(text.count) else { continue }
                let options = text.split { !$0.isLetter && $0 != "'" && $0 != "-" }
                    .map { String($0) }.filter { value in
                        value.allSatisfy { $0.isASCII && $0.isLetter } &&
                        allowed.contains(value.lowercased()) && !used.contains(value.lowercased())
                    }
                guard let word = options.max(by: { $0.count < $1.count }) else { continue }
                let cloze = text.replacingOccurrences(of: "\\b\(word)\\b", with: "____",
                                                       options: [.caseInsensitive,.regularExpression])
                guard cloze != text else { continue }
                taken.insert(i)
                used.insert(word.lowercased())
                after.append(PracticeItem("Which word is missing?\n“\(cloze)”", word + "\n" + text,
                                          "点击回听，写出空缺处的单词。", i))
                break
            }
        }
        if after.count < 4, let i = cues.indices.last {
            after.append(PracticeItem("Can you write down the final line exactly as you hear it?",
                                      cues[i].text, "听写最后一句。", i))
        }
        if after.count < 4, let term = terms.first {
            after.append(PracticeItem("How could you use “\(term.word)” in a sentence about your own life?",
                                      "Last week, I …", "用这个词描述自己的经历。"))
        }
        if after.count < 4 {
            after.append(PracticeItem("Which phrase would you like to remember, and why?",
                                      "I’d like to remember … because …", "选出想记住的表达并说说原因。"))
        }
        after.append(PracticeItem("How did the recording compare with your prediction? Give one detail.",
                                  "I expected … What I actually heard was …", "听前的预测和实际内容有什么异同？请举一个细节。"))
        return Self(before: before, after: after)
    }
}

