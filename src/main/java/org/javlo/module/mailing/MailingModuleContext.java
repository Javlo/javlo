package org.javlo.module.mailing;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.apache.commons.lang3.StringUtils;
import org.javlo.bean.LinkToRenderer;
import org.javlo.config.StaticConfig;
import org.javlo.context.ContentContext;
import org.javlo.context.GlobalContext;
import org.javlo.helper.NetHelper;
import org.javlo.helper.StringHelper;
import org.javlo.helper.URLHelper;
import org.javlo.i18n.I18nAccess;
import org.javlo.mailing.DKIMFactory;
import org.javlo.mailing.Mailing;
import org.javlo.message.GenericMessage;
import org.javlo.message.MessageRepository;
import org.javlo.module.core.AbstractModuleContext;
import org.javlo.module.core.IMainModuleName;
import org.javlo.module.core.Module;
import org.javlo.module.core.ModuleException;
import org.javlo.module.core.ModulesContext;
import org.javlo.service.UnsubscribeService;
import org.javlo.user.AdminUserFactory;
import org.javlo.user.IUserFactory;
import org.javlo.user.IUserInfo;
import org.javlo.user.User;
import org.javlo.user.UserFactory;

//TODO Use MailingBuilder
public class MailingModuleContext extends AbstractModuleContext {

	private static Logger logger = Logger.getLogger(MailingModuleContext.class.getName());

	private static final String MODULE_NAME = IMainModuleName.MAILING;

	public static MailingModuleContext getInstance(HttpServletRequest request) throws ModuleException, FileNotFoundException, IOException, InstantiationException, IllegalAccessException {
		GlobalContext globalContext = GlobalContext.getInstance(request);
		HttpSession session = request.getSession();
		Module module = ModulesContext.getInstance(session, globalContext).searchModule(MODULE_NAME);

		MailingModuleContext outContext = (MailingModuleContext) AbstractModuleContext.getInstance(session, globalContext, module, MailingModuleContext.class);

		if (globalContext.getMailingReport().trim().length() > 0 && outContext.getReportTo() == null) {
			outContext.setReportTo(globalContext.getMailingReport());
		}

		if (globalContext.getMailingSubject().trim().length() > 0 && outContext.getSubject() == null) {
			outContext.setSubject(globalContext.getMailingSubject());
		}

		if (globalContext.getMailingSenders().trim().length() > 0 && outContext.getSender() == null) {
			outContext.setSender(StringUtils.split(globalContext.getMailingSenders(), ",")[0]);
		}

		if (outContext.navigation.size() == 0) {
			LinkToRenderer defaultNav = new LinkToRenderer(I18nAccess.getInstance(request).getText("mailing.title.send"), "send", "../content/jsp/preview.jsp");
			outContext.navigation.add(defaultNav);
			outContext.navigation.add(new LinkToRenderer(I18nAccess.getInstance(request).getText("mailing.title.history"), "history", "jsp/history.jsp"));
			outContext.navigation.add(new LinkToRenderer(I18nAccess.getInstance(request).getText("mailing.title.queue"), "queue", "jsp/queue.jsp"));
			outContext.navigation.add(new LinkToRenderer(I18nAccess.getInstance(request).getText("mailing.title.unsubscribe"), "unsubscribe", "jsp/unsubscribe.jsp"));
			outContext.setCurrentLink(defaultNav.getName());
		}

		return outContext;
	}

	private String currentTemplate;
	private String sender;
	private String subject;
	private String reportTo;
	private List<String> groups;
	private List<String> adminGroups;
	private String recipients;
	private String structuredRecipients;
	private boolean isTestMailing;
	private Set<InternetAddress> allRecipients = new LinkedHashSet<InternetAddress>();
	private final List<LinkToRenderer> navigation = new LinkedList<LinkToRenderer>();

	@Override
	public List<LinkToRenderer> getNavigation() {
		return navigation;
	}

	@Override
	public void init() {
	}

	@Override
	public LinkToRenderer getHomeLink() {
		return null;
	}

	public void setCurrentTemplate(String currentTemplate) {
		this.currentTemplate = currentTemplate;
	}

	public String getCurrentTemplate() {
		return currentTemplate;
	}

	public String getSender() {
		return sender;
	}

	public void setSender(String sender) {
		this.sender = sender;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(String subject) {
		this.subject = subject;
	}

	public String getReportTo() {
		return reportTo;
	}

	public void setReportTo(String reportTo) {
		this.reportTo = reportTo;
	}

	public List<String> getGroups() {
		return groups;
	}

	public void setGroups(List<String> groups) {
		this.groups = groups;
	}

	public String getRecipients() {
		return recipients;
	}

	public void setRecipients(String recipients) {
		this.recipients = recipients;
	}

	public boolean isTestMailing() {
		return isTestMailing;
	}

	public void setTestMailing(boolean isTest) {
		this.isTestMailing = isTest;
	}

	public Set<InternetAddress> getAllRecipients() {
		return allRecipients;
	}

	public void setAllRecipients(Set<InternetAddress> allRecipients) {
		this.allRecipients = allRecipients;
	}

	public boolean validate(ContentContext ctx) {
		try {
			HttpServletRequest request = ctx.getRequest();
			GlobalContext globalContext = GlobalContext.getInstance(request);
			IUserFactory userFactory = UserFactory.createUserFactory(globalContext, request.getSession());
			IUserFactory adminUserFactory = AdminUserFactory.createUserFactory(globalContext, request.getSession());

			if (sender == null || (sender = sender.trim()).isEmpty()) {
				String msg = i18nAccess.getText("mailing.message.sender.mandatory");
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.ALERT));
				return false;
			}
			if (!StringHelper.isMail(sender)) {
				String msg = i18nAccess.getText("mailing.message.sender.not-valid");
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.ALERT));
				return false;
			}
			if (subject == null || (subject = subject.trim()).isEmpty()) {
				String msg = i18nAccess.getText("mailing.message.subject.mandatory");
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.ALERT));
				return false;
			}
			if (reportTo == null || (reportTo = reportTo.trim()).isEmpty()) {
				String msg = i18nAccess.getText("mailing.message.report-to.mandatory");
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.ALERT));
				return false;
			}
			if (!StringHelper.isMail(reportTo)) {
				String msg = i18nAccess.getText("mailing.message.report-to.not-valid");
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.ALERT));
				return false;
			}
			allRecipients.clear();
			if (groups != null) {
				for (String group : groups) {
					List<IUserInfo> users = userFactory.getUserInfoForRoles(new String[] { group });
					for (IUserInfo user : users) {
						if (!StringHelper.isEmpty(user.getEmail())) {
							InternetAddress email = user.getInternetAddress();
							if (!allRecipients.contains(email)) {
								allRecipients.add(email);
							}
						}
					}
				}
			}
			if (adminGroups != null) {
				for (String group : adminGroups) {
					List<IUserInfo> users = adminUserFactory.getUserInfoForRoles(new String[] { group });
					for (IUserInfo user : users) {
						if (!StringHelper.isEmpty(user.getEmail())) {
							InternetAddress email = new InternetAddress(user.getEmail(), StringHelper.neverNull(user.getFirstName()) + " " + StringHelper.neverNull(user.getLastName()));
							if (!allRecipients.contains(email)) {
								allRecipients.add(email);
							}
						}
					}
				}
			}
			if (recipients != null) {
				for (String fullEmail : StringHelper.searchEmail(recipients)) {
					InternetAddress email = new InternetAddress(fullEmail);
					if (!allRecipients.contains(email)) {
						allRecipients.add(email);
					}
				}
			}
			if (structuredRecipients != null) {
				for (InternetAddress email : StringHelper.searchStructuredEmail(structuredRecipients)) {
					if (!allRecipients.contains(email)) {
						allRecipients.add(email);
					}
				}
			}
			/** retirer les adresses désabonnées, quelle que soit leur origine **/
			UnsubscribeService unsubscribeService = UnsubscribeService.getInstance(ctx.getGlobalContext());
			Collection<String> targetedRoles = groups == null ? new LinkedList<String>() : new LinkedList<String>(groups);
			Iterator<InternetAddress> recipientIterator = allRecipients.iterator();
			while (recipientIterator.hasNext()) {
				if (unsubscribeService.isUnsubscribed(recipientIterator.next().getAddress(), targetedRoles)) {
					recipientIterator.remove();
				}
			}
			return true;
		} catch (UnsupportedEncodingException ex) {
			throw new RuntimeException(ex);
		} catch (AddressException ex) {
			throw new RuntimeException(ex);
		}
	}

	public void reset() {
		sender = null;
		subject = null;
		reportTo = null;
		groups = null;
		adminGroups = null;
		recipients = null;
		structuredRecipients = null;
		isTestMailing = false;
		allRecipients.clear();
	}

	public void sendMailing(ContentContext ctx) throws Exception {
		logger.info("sendMailing - subject: " + subject + " | sender: " + sender + " | groups: " + groups + " | pageId: " + ctx.getCurrentPage().getId() + " | recipients count: " + allRecipients.size() + " | testMailing: " + isTestMailing + " | currentUser: " + (ctx.getCurrentEditUser() != null ? ctx.getCurrentEditUser().getLogin() : "anonymous"));
		ContentContext pageCtx = ctx.getContextWithOtherRenderMode(ContentContext.PAGE_MODE);
		pageCtx.setAbsoluteURL(true);
		pageCtx.resetDMZServerInter();
		//URL url = new URL(URLHelper.createURL(pageCtx) + ";jsessionid=" + ctx.getRequest().getRequestedSessionId());
		URL url = new URL(URLHelper.createURL(pageCtx));

		GlobalContext globalContext = GlobalContext.getInstance(ctx.getRequest());

		Mailing m = new Mailing();
		m.setFrom(new InternetAddress(sender));
		m.setReceivers(allRecipients);
		m.setSubject(subject);
		m.setPageId(ctx.getCurrentPage().getId());
		m.setAdminEmail(globalContext.getAdministratorEmail());
		m.setNotif(new InternetAddress(reportTo));
		m.setContextKey(ctx.getGlobalContext().getContextKey());

		m.setSmtpHost(ctx.getGlobalContext().getSMTPHost());
		m.setSmtpPort(ctx.getGlobalContext().getSMTPPort());
		m.setSmtpUser(ctx.getGlobalContext().getSMTPUser());
		m.setSmtpPassword(ctx.getGlobalContext().getSMTPPassword());
		
		if (!StringHelper.isEmpty(ctx.getGlobalContext().getUnsubscribeLink())) {
			String link = ctx.getGlobalContext().getUnsubscribeLink();
			if (link.contains("page:")) {
				link = URLHelper.replacePageReference(ctx.getContextForAbsoluteURL().getContextWithOtherRenderMode(ContentContext.VIEW_MODE), link);
			}
			m.setManualUnsubscribeLink(link);
		} else {
			/**
			 * L'URL de l'en-tête List-Unsubscribe doit être en VIEW_MODE, pas en
			 * PAGE_MODE. web.xml mappe '/page/*' sur ContentOnlyServlet, qui
			 * n'appelle jamais ServletHelper.execAction : le paramètre webaction
			 * y serait ignoré et le désabonnement ne se produirait pas. Seul
			 * '/view/*' (AccessServlet) exécute les actions. On repart de pageCtx
			 * qui porte déjà setAbsoluteURL(true) et resetDMZServerInter() : le
			 * lien doit être absolu (une URL relative est inutilisable dans un
			 * en-tête de mail, et UnsubscribeInfo.oneClick exige 'https://') et
			 * doit porter l'hôte public, jamais l'hôte interne du serveur DMZ.
			 */
			ContentContext viewCtx = pageCtx.getContextWithOtherRenderMode(ContentContext.VIEW_MODE);
			m.setUnsubscribeURL(URLHelper.createURL(viewCtx));
		}
		m.setTest(isTestMailing());

		StaticConfig sc = ctx.getGlobalContext().getStaticConfig();
		String content;
		if (sc.getApplicationLogin() != null) {
			content = NetHelper.readPageForMailing(url, sc.getApplicationLogin(), sc.getApplicationPassword());
		} else {
			content = NetHelper.readPageForMailing(url, createMailingToken(ctx, url));
		}
		if (StringHelper.isEmpty(content)) {
			logger.severe("error on read (content " + (content == null ? "null" : "empty") + ", mailing will be ignored by the mailing thread) : " + url);
		}
		m.setContent(content);
		m.setHtml(true);
		m.setRoles(groups);
		m.setSendDate(new Date());

		Map<InternetAddress, IUserInfo> users = new HashMap<InternetAddress, IUserInfo>();
		if (globalContext.getStaticConfig().isMailingWidthUserInfo()) {
			for (IUserInfo userInfo : UserFactory.createUserFactory(globalContext, ctx.getRequest().getSession()).getUserInfoList()) {
				if (!Collections.disjoint(userInfo.getRoles(), groups)) {
					users.put(userInfo.getInternetAddress(), userInfo);
				}
			}
			m.setUsers(users);
		}

		if (DKIMFactory.isDkimDefined(globalContext)) {
			m.setDkimDomain(globalContext.getDKIMDomain());
			m.setDkimSelector(globalContext.getDKIMSelector());
			m.store(ctx.getRequest().getSession().getServletContext());
			m.storePrivateKeyFile(DKIMFactory.getDKIMPrivateKeyFile(globalContext));
		} else {
			m.store(ctx.getRequest().getSession().getServletContext());	
		}		
	}

	/**
	 * create a mailing token (single use, 1 minute) for the current edit user, used by the server to read the page of the mailing.
	 * The internal user token is never sent on the network.
	 * @return the mailing token, null if no token found for the user (the page will be read as anonymous).
	 */
	public static String createMailingToken(ContentContext ctx, Object url) throws IOException {
		GlobalContext globalContext = ctx.getGlobalContext();
		String login = ctx.getCurrentEditUser().getLogin();
		AdminUserFactory adminUserFactory = AdminUserFactory.createUserFactory(globalContext, ctx.getRequest().getSession());
		User user = adminUserFactory.getUser(login);
		String token = null;
		if (user != null) {
			/** token created and stored (encrypted) if not exist **/
			token = adminUserFactory.getTokenCreateIfNotExist(user);
		} else {
			/** user defined in the static config (ex: admin), not in the admin user list : use its in memory token (see EditContext.hardLoginByToken) **/
			User hardUser = globalContext.getStaticConfig().getEditUsers().get(login);
			if (hardUser != null && hardUser.getUserInfo() != null && !StringHelper.isEmpty(hardUser.getUserInfo().getToken())) {
				token = hardUser.getUserInfo().getToken();
			}
		}
		if (StringHelper.isEmpty(token)) {
			logger.severe("no token found for user '" + login + "', the page will be read as anonymous : " + url);
			return null;
		}
		logger.info("read page for mailing with a single use token of user '" + login + "' (" + (user != null ? "admin user" : "static config user") + ")");
		return globalContext.createMailingToken(token);
	}

	public String getStructuredRecipients() {
		return structuredRecipients;
	}

	public void setStructuredRecipients(String structuredRecipients) {
		this.structuredRecipients = structuredRecipients;
	}

	public List<String> getAdminGroups() {
		return adminGroups;
	}

	public void setAdminGroups(List<String> adminGroups) {
		this.adminGroups = adminGroups;
	}

	
}
