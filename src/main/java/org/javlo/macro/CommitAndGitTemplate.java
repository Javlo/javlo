package org.javlo.macro;

import org.javlo.context.ContentContext;
import org.javlo.helper.StringHelper;
import org.javlo.message.GenericMessage;
import org.javlo.message.MessageRepository;
import org.javlo.template.Template;

import java.util.Map;

public class CommitAndGitTemplate extends AbstractMacro {

    @Override
    public String getName() {
        return "git-co-and-commit-template";
    }

    @Override
    public String perform(ContentContext ctx, Map<String, Object> params) throws Exception {
        Template template = ctx.getCurrentTemplate();
        /* read before the commit : the config is reloaded from the checkout */
        boolean git = !StringHelper.isEmpty(template.getGitUrl());
        String branch = template.getGitBranch();

        String error = template.clearRendererAndGit(ctx);
        if (error != null) {
            return error;
        }

        GenericMessage msg;
        if (git) {
            msg = new GenericMessage("git update (branch : " + branch + ") and template commit done : " + template.getName(), GenericMessage.SUCCESS);
        } else {
            msg = new GenericMessage("template commit done, but no git update (git.url not defined) : " + template.getName(), GenericMessage.ALERT);
        }
        MessageRepository.getInstance(ctx).setGlobalMessage(msg);
        return null;
    }

    @Override
    public boolean isPreview() {
        return true;
    }

}
