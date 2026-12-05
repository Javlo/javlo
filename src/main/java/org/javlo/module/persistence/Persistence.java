package org.javlo.module.persistence;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.commons.fileupload2.core.FileItem;
import org.javlo.actions.AbstractModuleAction;
import org.javlo.component.core.IContentVisualComponent;
import org.javlo.component.dynamic.DynamicComponent;
import org.javlo.component.form.SmartGenericForm;
import org.javlo.context.ContentContext;
import org.javlo.context.GlobalContext;
import org.javlo.helper.NavigationHelper;
import org.javlo.helper.ResourceHelper;
import org.javlo.helper.StringHelper;
import org.javlo.helper.URLHelper;
import org.javlo.i18n.I18nAccess;
import org.javlo.message.GenericMessage;
import org.javlo.message.MessageRepository;
import org.javlo.module.content.Edit;
import org.javlo.module.core.ModulesContext;
import org.javlo.navigation.MenuElement;
import org.javlo.service.ContentService;
import org.javlo.service.PersistenceService;
import org.javlo.service.RequestService;
import org.javlo.servlet.zip.ZipManagement;
import org.javlo.utils.UnclosableInputStream;
import org.javlo.xml.NodeXML;
import org.javlo.xml.XMLFactory;

public class Persistence extends AbstractModuleAction {

	private static Logger logger = Logger.getLogger(Persistence.class.getName());

	@Override
	public String getActionGroupName() {
		return "persistence";
	}

	public static final class ExportBean {
		private String label;
		private String csvURL;
		private String excelURL;

		public ExportBean(String label, String csvURL, String excelURL) {
			super();
			this.label = label;
			this.csvURL = csvURL;
			this.excelURL = excelURL;
		}

		public String getLabel() {
			return label;
		}

		public void setLabel(String label) {
			this.label = label;
		}

		public String getCsvURL() {
			return csvURL;
		}

		public void setCsvURL(String csvURL) {
			this.csvURL = csvURL;
		}

		public String getExcelURL() {
			return excelURL;
		}

		public void setExcelURL(String excelURL) {
			this.excelURL = excelURL;
		}

	}

	@Override
	public String prepare(ContentContext ctx, ModulesContext modulesContext) throws Exception {
		String msg = super.prepare(ctx, modulesContext);

		GlobalContext globalContext = GlobalContext.getInstance(ctx.getRequest());
		PersistenceService persistenceService = PersistenceService.getInstance(globalContext);
		ctx.getRequest().setAttribute("persistences", persistenceService.getPersistences());

		/** download **/
		ctx.getRequest().setAttribute("downloadAll", URLHelper.createStaticURL(ctx, "/zip/" + globalContext.getContextKey() + ".zip"));
		ctx.getRequest().setAttribute("download", URLHelper.createStaticURL(ctx, "/zip/" + globalContext.getContextKey() + "_xml.zip?filter=xml"));

		ContentContext absCtx = ctx.getContextForAbsoluteURL();
		absCtx.setArea(null);
		ContentService content = ContentService.getInstance(ctx.getRequest());
		List<String> allExportType = new LinkedList<String>();
		for (IContentVisualComponent comp : content.getAllContent(absCtx)) {
			if (comp instanceof DynamicComponent) {
				if (!allExportType.contains(comp.getType())) {
					allExportType.add(comp.getType());
				}
			}
		}
		Collections.sort(allExportType);
		List<ExportBean> beans = new LinkedList<ExportBean>();
		for (String type : allExportType) {
			String csvURL = URLHelper.createStaticURL(absCtx, "/expcomp/" + ctx.getRequestContentLanguage() + '/' + type + ".csv");
			String excelURL = URLHelper.createStaticURL(absCtx, "/expcomp/" + ctx.getRequestContentLanguage() + '/' + type + ".xlsx");
			beans.add(new ExportBean(type, csvURL, excelURL));
		}
		ctx.getRequest().setAttribute("exportLinks", beans);
		if (!StringHelper.isEmpty(ctx.getCurrentUser().getUserInfo().getToken())) {
			/* one time token : single use, one token by link */
			ctx.getRequest().setAttribute("token", globalContext.createOneTimeToken(ctx.getCurrentUser().getUserInfo().getToken()));
			ctx.getRequest().setAttribute("tokenAll", globalContext.createOneTimeToken(ctx.getCurrentUser().getUserInfo().getToken()));
		}

		File genericFileFolder = new File(URLHelper.mergePath(globalContext.getDataFolder(), globalContext.getStaticConfig().getStaticFolder(), SmartGenericForm.FOLDER));
		if (genericFileFolder.exists() && genericFileFolder.list().length > 0) {
			String formCSVLink = URLHelper.createResourceURL(ctx, SmartGenericForm.FOLDER + ".csv");
			String formXLSXLink = URLHelper.createResourceURL(ctx, SmartGenericForm.FOLDER + ".xlsx");
			ctx.getRequest().setAttribute("formCSVLink", formCSVLink);
			ctx.getRequest().setAttribute("formXLSXLink", formXLSXLink);
		}

		return msg;
	}

	public static String performUpload(RequestService requestService, HttpServletRequest request, HttpServletResponse response, ContentContext ctx, ContentService content, I18nAccess i18nAccess) throws Exception {

		Collection<FileItem> fileItems = requestService.getAllFileItem();

		String urlParam = requestService.getParameter("url", "");
		if (urlParam.trim().length() > 0) {
			URL url = new URL(urlParam);
			InputStream in = url.openStream();
			try {
				ZipManagement.uploadZipFile(ctx, in);
			} finally {
				ResourceHelper.closeResource(in);
			}
			content.releasePreviewNav(ctx);
			ctx.getGlobalContext().initDataFile();
			String msg = i18nAccess.getText("edit.message.uploaded");
			MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.INFO), false);
		}

		for (FileItem item : fileItems) {
			try {
				if (StringHelper.getFileExtension(item.getName()).equalsIgnoreCase("zip")) {
					InputStream in = item.getInputStream();
					try {
						ZipManagement.uploadZipFile(ctx, in);
					} finally {
						ResourceHelper.closeResource(in);
					}
					content.releasePreviewNav(ctx);
					ctx.getGlobalContext().initDataFile();
					String msg = i18nAccess.getText("edit.message.uploaded");
					MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(msg, GenericMessage.INFO), false);
				}
			} catch (Exception e) {
				e.printStackTrace();
				return e.getMessage();
			}
		}
		return null;
	}

	public static String performImportpage(RequestService requestService, ContentContext ctx, HttpServletRequest request, MenuElement currentPage, I18nAccess i18nAccess) throws Exception {
		
		if (!Edit.checkPageSecurity(ctx)) {
			logger.warning("security error");
			return null;
		}
		
		String importURL = requestService.getParameter("import-url", null);
		String importZIP = requestService.getParameter("import-file", null);
		
		if (!StringHelper.isEmpty(importZIP)) {
			int countResources = 0;
			for (FileItem item : requestService.getAllFileItem()) {
				if (StringHelper.getFileExtension(item.getName()).equals("zip")) {
					ZipInputStream zipIn = new ZipInputStream(item.getInputStream());
					ZipEntry entry = zipIn.getNextEntry();
					NodeXML node = null;
					while (entry != null) {
						try {
							if (entry.getName().equals("content.xml")) {
								InputStream in = new UnclosableInputStream(zipIn);
								node = XMLFactory.getFirstNode(in);
								NodeXML pageNode = node.getChild("page");
								GlobalContext globalContext = GlobalContext.getInstance(request);
								PersistenceService persistenceService = PersistenceService.getInstance(globalContext);
								NavigationHelper.importPage(ctx, persistenceService, pageNode, currentPage, ctx.getLanguage(), true);
							} else {
								ZipManagement.saveFile(request.getServletContext(), ctx.getGlobalContext().getDataFolder(), entry.getName(), zipIn);
								countResources++;
							}
						} catch (Exception e) {
							e.printStackTrace();
							logger.warning("Error on file : " + entry.getName() + " (" + e.getMessage() + ')');
						}
						entry = zipIn.getNextEntry();
					}
					if (node != null) {
						NodeXML resourcesNode = node.getChild("resources");
						if (resourcesNode != null) {
							String baseURL = resourcesNode.getAttributeValue("url");
							if (baseURL != null) {
								/*
								 * files will not realy downloaded because he already exist, this method is call
								 * for update metadata
								 */
								ResourceHelper.downloadResource(ctx, ctx.getGlobalContext().getDataFolder(), baseURL, resourcesNode);
							}
						} else {
							logger.warning("resources node not found in zip : " + importZIP);
						}
					}
					zipIn.close();
					MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(i18nAccess.getText("persistence.message.imported", new String[][] { { "countResources", "" + countResources } }), GenericMessage.INFO), false);
				} else if (StringHelper.getFileExtension(item.getName()).equals("xml")) {
					InputStream in = item.getInputStream();
					NodeXML node = XMLFactory.getFirstNode(in);
					NodeXML pageNode = node.getChild("page");
					GlobalContext globalContext = GlobalContext.getInstance(request);
					PersistenceService persistenceService = PersistenceService.getInstance(globalContext);
					NavigationHelper.importPage(ctx, persistenceService, pageNode, currentPage, ctx.getLanguage(), true);
				}
			}
		} else if (importURL != null) {
			String XMLURL = StringHelper.changeFileExtension(importURL, "xml");
			InputStream in = null;

			int countResources = 0;

			try {
				URL url = new URL(XMLURL);
				in = url.openStream();
				NodeXML node = XMLFactory.getFirstNode(in);
				NodeXML pageNode = node.getChild("page");
				logger.info("import #pages : " + pageNode.getAllChildren().size());
				GlobalContext globalContext = GlobalContext.getInstance(request);
				PersistenceService persistenceService = PersistenceService.getInstance(globalContext);
				NavigationHelper.importPage(ctx, persistenceService, pageNode, currentPage, ctx.getLanguage(), true);
				NodeXML resourcesNode = node.getChild("resources");
				if (resourcesNode != null) {
					String baseURL = resourcesNode.getAttributeValue("url");
					if (baseURL != null) {
						ResourceHelper.downloadResource(ctx, globalContext.getDataFolder(), baseURL, resourcesNode);
						countResources++;
					}
				} else {
					logger.warning("resources node not found in : " + url);
				}
				MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(i18nAccess.getText("persistence.message.imported", new String[][] { { "countResources", "" + countResources } }), GenericMessage.INFO), false);
			} catch (Exception e) {
				e.printStackTrace();
				MessageRepository.getInstance(ctx).setGlobalMessage(new GenericMessage(e.getMessage(), GenericMessage.ERROR));
			} finally {
				ResourceHelper.closeResource(in);
			}
		} else {
			return "bad parameters : need 'import-url'.";
		}
		return null;
	}

	public static String performRestore(RequestService rs, ContentContext ctx, ContentService content, GlobalContext globalContext, MessageRepository messageRepository, I18nAccess i18nAccess) throws Exception {
		String newServiceStr = rs.getParameter("version", null);
		PersistenceService persistenceService = PersistenceService.getInstance(globalContext);
		if (newServiceStr == null) {
			String fileName = rs.getParameter("file", null);
			if (fileName == null) {
				return "bad request structure : need 'version' or 'file' arameter.";
			}
			File file = new File(URLHelper.mergePath(persistenceService.getBackupDirectory(), fileName));
			if (!file.exists()) {
				return "file not found : "+file;
			} else {
				persistenceService.getDirectory();
				ZipFile zip = new ZipFile(file);
				try {
				Enumeration<? extends ZipEntry> entries = zip.entries();
				if (entries.hasMoreElements()) {
					ZipEntry e = entries.nextElement();
					InputStream in = zip.getInputStream(e);
					try {
						String xml = ResourceHelper.writeStreamToString(in, ContentContext.CHARACTER_ENCODING);
						File newTargetFile = persistenceService.getXMLPersistenceFile(ContentContext.PREVIEW_MODE, persistenceService.getVersion()+1);
						ResourceHelper.writeStringToFile(newTargetFile, xml, ContentContext.CHARACTER_ENCODING);
						persistenceService.setVersion(persistenceService.getVersion()+1);
						content.releasePreviewNav(ctx);
					} finally {
						in.close();
					}
				}
				} finally {
					zip.close();
				}
			}
		} else {
			int newVersion = Integer.parseInt(newServiceStr);
			
			persistenceService.setVersion(newVersion);
			content.releasePreviewNav(ctx);
			MessageRepository.getInstance(ctx).setGlobalMessageAndNotification(ctx, new GenericMessage(i18nAccess.getText("persistence.message.new-version", new String[][] { { "version", "" + newVersion } }), GenericMessage.INFO), false);
		}
		return null;
	}

	public static void main(String[] args) throws IOException {
		File file = new File ("C:\\Users\\user\\data\\javlo\\data-ctx\\data-javlo\\backup\\content_2.2018-04-09_19-13-04.xml.zip");
		ZipFile zip = new ZipFile(file);
		Enumeration<? extends ZipEntry> entries = zip.entries();
		while (entries.hasMoreElements()) {
			ZipEntry e = entries.nextElement();
			InputStream in = zip.getInputStream(e);
			String xml = ResourceHelper.writeStreamToString(in, "utf-8");
			System.out.println(xml);
			in.close();
		}
		zip.close();
	}

}
